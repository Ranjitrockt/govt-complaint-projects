package com.complaintSystem.service;

import static org.springframework.http.HttpStatus.*;

import com.complaintSystem.api.Api.FileInfo;
import com.complaintSystem.model.*;
import com.complaintSystem.repo.AttachmentRepository;

import jakarta.annotation.PreDestroy;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

@Service
@Slf4j
public class Evidence {
    private final Accounts accounts;
    private final Access access;
    private final Activity activity;
    private final AttachmentRepository files;
    private final S3Client s3;
    private final String bucket;
    private final Path folder;

    public Evidence(
            Accounts accounts,
            Access access,
            Activity activity,
            AttachmentRepository files,
            @Value("${app.upload-dir}") Path directory,
            @Value("${app.s3-bucket}") String bucket,
            @Value("${app.s3-region}") String region,
            Environment env) {
        this.accounts = accounts;
        this.access = access;
        this.activity = activity;
        this.files = files;
        this.bucket = bucket;
        this.folder = directory.toAbsolutePath().normalize();
        this.s3 =
                bucket.isBlank() || !env.matchesProfiles("prod")
                        ? null
                        : S3Client.builder().region(Region.of(region)).build();
    }

    @PreDestroy
    public void close() {
        if (s3 != null) s3.close();
    }

    @Transactional
    public FileInfo upload(long id, MultipartFile file) {
        var c = access.get(id, accounts.current(Role.CITIZEN), true);
        if (c.getStatus() == Status.RESOLVED)
            throw new ResponseStatusException(CONFLICT, "Complaint already resolved.");
        if (files.findByComplaintIdOrderById(id).size() >= 3)
            throw new ResponseStatusException(CONFLICT, "Three files already uploaded.");
        if (file.isEmpty() || file.getSize() > 5 * 1024 * 1024)
            throw new ResponseStatusException(
                    BAD_REQUEST, "Files must be nonempty and at most 5 MB.");
        String key = UUID.randomUUID().toString();
        try {
            byte[] data = file.getBytes();
            String type = detect(data);
            if (s3 == null) {
                Files.createDirectories(folder);
                Files.write(folder.resolve(key), data, StandardOpenOption.CREATE_NEW);
            } else {
                s3.putObject(
                        b -> b.bucket(bucket).key(key).contentType(type),
                        RequestBody.fromBytes(data));
            }
            TransactionSynchronizationManager.registerSynchronization(
                    new TransactionSynchronization() {
                        @Override
                        public void afterCompletion(int status) {
                            if (status != STATUS_ROLLED_BACK) return;
                            try {
                                if (s3 == null) Files.deleteIfExists(folder.resolve(key));
                                else s3.deleteObject(b -> b.bucket(bucket).key(key));
                            } catch (IOException | SdkException e) {
                                log.warn("Failed to clean up uncommitted file {}", key);
                            }
                        }
                    });
            Attachment a = new Attachment();
            a.setComplaint(c);
            a.setStorageKey(key);
            a.setMediaType(type);
            a.setSizeBytes(data.length);
            activity.record(c, "Citizen", "EVIDENCE", "Added a supporting document.");
            return FileInfo.of(files.save(a));
        } catch (IOException | SdkException e) {
            throw new ResponseStatusException(
                    SERVICE_UNAVAILABLE, "Evidence storage is unavailable.");
        }
    }

    private String detect(byte[] data) {
        String prefix = HexFormat.of().formatHex(data, 0, Math.min(data.length, 8));
        if (prefix.startsWith("255044462d")) return "application/pdf";
        if (prefix.startsWith("ffd8ff")) return "image/jpeg";
        if (prefix.equals("89504e470d0a1a0a")) return "image/png";
        throw new ResponseStatusException(
                UNSUPPORTED_MEDIA_TYPE, "Upload a PDF, JPEG or PNG file.");
    }

    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> download(long id, long fileId) {
        access.get(id, accounts.current(), false);
        Attachment a =
                files.findByIdAndComplaintId(fileId, id)
                        .orElseThrow(
                                () ->
                                        new ResponseStatusException(
                                                NOT_FOUND, "Attachment not found."));
        String key = a.getStorageKey();
        String ext =
                switch (a.getMediaType()) {
                    case "application/pdf" -> "pdf";
                    case "image/png" -> "png";
                    default -> "jpg";
                };
        try {
            byte[] bytes =
                    s3 == null
                            ? Files.readAllBytes(folder.resolve(key))
                            : s3.getObjectAsBytes(b -> b.bucket(bucket).key(key)).asByteArray();
            return ResponseEntity.ok()
                    .header(
                            "Content-Disposition",
                            "attachment; filename=evidence-" + fileId + "." + ext)
                    .contentType(MediaType.parseMediaType(a.getMediaType()))
                    .body(bytes);
        } catch (IOException | SdkException e) {
            throw new ResponseStatusException(
                    SERVICE_UNAVAILABLE, "Evidence storage is unavailable.");
        }
    }
}
