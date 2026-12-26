package com.complaintSystem.api;

import com.complaintSystem.model.*;
import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.*;

import java.time.Instant;
import java.util.List;

/** Incoming requests never choose the citizen ID, role or escalation level. */
public final class Api {
    private Api() {}

    public record Registration(
            @NotBlank @Size(max = 100) String name,
            @NotBlank @Email @Size(max = 254) String email,
            @Pattern(regexp = "[0-9]{10}") String mobileNumber,
            @NotBlank
                    @Size(min = 10, max = 64)
                    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
                    String password,
            @NotBlank @Size(max = 80) String district) {
        public String toString() {
            return "Registration[redacted]";
        }
    }

    public record Login(
            @NotBlank @Size(max = 254) String identifier,
            @NotBlank @Size(max = 128) @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
                    String password) {
        public String toString() {
            return "Login[redacted]";
        }
    }

    public record Staff(
            @jakarta.validation.Valid @NotNull Registration account,
            @NotNull Long departmentId,
            @NotNull Role role) {}

    public record Profile(
            Long id, String name, String email, String district, Role role, String department) {
        public static Profile of(User u) {
            return new Profile(
                    u.getId(),
                    u.getName(),
                    u.getEmail(),
                    u.getDistrict(),
                    u.getRole(),
                    u.getDepartment() == null ? null : u.getDepartment().getName());
        }
    }

    public record Session(String token, long expiresIn, Profile user) {}

    public record DepartmentInput(
            @NotBlank @Pattern(regexp = "[A-Z_]{2,40}") String code,
            @NotBlank @Size(max = 100) String name,
            @NotBlank @Size(max = 500) String description) {}

    public record NewComplaint(
            @NotBlank @Size(min = 4, max = 150) String title,
            @NotBlank @Size(min = 10, max = 4000) String description,
            @NotBlank @Size(max = 40) String category,
            @NotBlank @Size(max = 80) String district) {}

    public record Transition(@NotNull Status status, @NotBlank @Size(max = 1500) String note) {}

    public record Assignment(@NotNull Long officerId) {}

    public record Feedback(
            @Min(1) @Max(5) int stars, @NotBlank @Size(max = 1000) String feedback) {}

    public record Ticket(
            Long id,
            String title,
            String district,
            String department,
            Long departmentId,
            String officer,
            Status status,
            int escalation,
            Instant createdAt,
            Instant updatedAt) {
        public static Ticket of(Complaint c) {
            return new Ticket(
                    c.getId(),
                    c.getTitle(),
                    c.getDistrict(),
                    c.getDepartment().getName(),
                    c.getDepartment().getId(),
                    c.getOfficer() == null ? null : c.getOfficer().getName(),
                    c.getStatus(),
                    c.getEscalation(),
                    c.getCreatedAt(),
                    c.getUpdatedAt());
        }
    }

    public record Entry(String actor, String action, String note, Instant at) {}

    public record FileInfo(Long id, String mediaType, long sizeBytes) {
        public static FileInfo of(Attachment a) {
            return new FileInfo(a.getId(), a.getMediaType(), a.getSizeBytes());
        }
    }

    public record Detail(
            Ticket ticket,
            String description,
            List<Entry> history,
            List<FileInfo> attachments,
            Feedback rating) {}

    public record Notification(Long id, Long complaintId, String message, Instant at) {}

    public record Results(List<Ticket> items, int page, int size, long total, int pages) {}
}
