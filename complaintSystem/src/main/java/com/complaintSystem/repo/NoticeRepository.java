package com.complaintSystem.repo;

import com.complaintSystem.model.Notice;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface NoticeRepository extends JpaRepository<Notice, Long> {
    List<Notice> findFirst50ByUserIdOrderByIdDesc(Long id);

    List<Notice> findFirst20BySentFalseAndAttemptsLessThanOrderById(int max);
}
