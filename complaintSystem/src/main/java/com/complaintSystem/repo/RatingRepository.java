package com.complaintSystem.repo;

import com.complaintSystem.model.Rating;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface RatingRepository extends JpaRepository<Rating, Long> {
    Optional<Rating> findByComplaintId(Long id);
}
