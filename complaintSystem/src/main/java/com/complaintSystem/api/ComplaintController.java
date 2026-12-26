package com.complaintSystem.api;

import com.complaintSystem.api.Api.*;
import com.complaintSystem.model.Status;
import com.complaintSystem.service.*;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;

import jakarta.validation.Valid;

import lombok.RequiredArgsConstructor;

import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api")
@SecurityRequirement(name = "bearer")
@RequiredArgsConstructor
public class ComplaintController {
    private final ComplaintService service;
    private final Evidence evidence;

    @GetMapping("/complaints")
    public Results search(
            @RequestParam(required = false) Status status,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return service.list(status, departmentId, q, page, size);
    }

    @PostMapping("/complaints")
    @ResponseStatus(HttpStatus.CREATED)
    public Ticket submit(@Valid @RequestBody NewComplaint complaint) {
        return service.create(complaint);
    }

    @GetMapping("/complaints/{id}")
    public Detail get(@PathVariable long id) {
        return service.detail(id);
    }

    @PatchMapping("/complaints/{id}/status")
    public Ticket update(@PathVariable long id, @Valid @RequestBody Transition change) {
        return service.change(id, change);
    }

    @PatchMapping("/complaints/{id}/assignment")
    public Ticket assign(@PathVariable long id, @Valid @RequestBody Assignment assignment) {
        return service.assign(id, assignment);
    }

    @PostMapping("/complaints/{id}/rating")
    @ResponseStatus(HttpStatus.CREATED)
    public Feedback rate(@PathVariable long id, @Valid @RequestBody Feedback feedback) {
        return service.rate(id, feedback);
    }

    @PostMapping(
            value = "/complaints/{id}/attachments",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public FileInfo upload(@PathVariable long id, @RequestPart("file") MultipartFile file) {
        return evidence.upload(id, file);
    }

    @GetMapping("/complaints/{id}/attachments/{fileId}")
    public ResponseEntity<byte[]> download(@PathVariable long id, @PathVariable long fileId) {
        return evidence.download(id, fileId);
    }

    @GetMapping("/notifications")
    public List<Notification> notices() {
        return service.notifications();
    }
}
