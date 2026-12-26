package com.complaintSystem.repo;

import com.complaintSystem.model.Complaint;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ComplaintRepository
        extends JpaRepository<Complaint, Long>, JpaSpecificationExecutor<Complaint> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Complaint c where c.id = :id")
    Optional<Complaint> lockById(@Param("id") Long id);

    @Query(
            """
            select c.id from Complaint c where c.status <> com.complaintSystem.model.Status.RESOLVED
              and ((c.escalation = 0 and c.createdAt <= :senior)
                or (c.escalation = 1 and c.createdAt <= :admin))
            order by c.createdAt, c.id
            """)
    List<Long> overdue(
            @Param("senior") Instant senior, @Param("admin") Instant admin, Pageable limit);
}
