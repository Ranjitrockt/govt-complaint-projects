package com.complaintSystem.repo;

import com.complaintSystem.model.Attachment;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AttachmentRepository extends JpaRepository<Attachment, Long> {
    List<Attachment> findByComplaintIdOrderById(Long id);

    Optional<Attachment> findByIdAndComplaintId(Long id, Long complaintId);
}
