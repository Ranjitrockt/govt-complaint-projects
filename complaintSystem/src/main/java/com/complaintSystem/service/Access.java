package com.complaintSystem.service;

import static org.springframework.http.HttpStatus.NOT_FOUND;

import com.complaintSystem.model.*;
import com.complaintSystem.repo.ComplaintRepository;

import jakarta.persistence.criteria.Predicate;

import lombok.RequiredArgsConstructor;

import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

@Component
@RequiredArgsConstructor
class Access {
    private final ComplaintRepository complaints;

    Complaint get(long id, User user, boolean write) {
        Complaint c =
                (write ? complaints.lockById(id) : complaints.findById(id))
                        .orElseThrow(Access::missing);
        boolean visible =
                switch (user.getRole()) {
                    case ADMIN -> true;
                    case CITIZEN -> c.getUser().getId().equals(user.getId());
                    case OFFICER ->
                            c.getOfficer() != null && c.getOfficer().getId().equals(user.getId());
                    case SENIOR -> c.getEscalation() >= 1 && matches(user, c);
                };
        if (!visible) throw missing();
        return c;
    }

    static boolean matches(User officer, Complaint c) {
        return officer.getDepartment() != null
                && officer.getDepartment().getId().equals(c.getDepartment().getId())
                && officer.getDistrict().equalsIgnoreCase(c.getDistrict());
    }

    private static ResponseStatusException missing() {
        return new ResponseStatusException(NOT_FOUND, "Complaint not found.");
    }

    Specification<Complaint> visible(User user, Status status, Long departmentId, String keyword) {
        return (c, query, cb) -> {
            List<Predicate> terms = new ArrayList<>();
            switch (user.getRole()) {
                case CITIZEN -> terms.add(cb.equal(c.get("user"), user));
                case OFFICER -> terms.add(cb.equal(c.get("officer"), user));
                case SENIOR -> {
                    terms.add(cb.equal(c.get("department"), user.getDepartment()));
                    terms.add(
                            cb.equal(
                                    cb.lower(c.get("district")),
                                    user.getDistrict().toLowerCase(Locale.ROOT)));
                    terms.add(cb.ge(c.get("escalation"), 1));
                }
                case ADMIN -> {}
            }
            if (status != null) terms.add(cb.equal(c.get("status"), status));
            if (departmentId != null)
                terms.add(cb.equal(c.get("department").get("id"), departmentId));
            if (keyword != null && !keyword.isBlank()) {
                String literal = keyword.strip().toLowerCase(Locale.ROOT);
                terms.add(
                        cb.or(
                                cb.gt(cb.locate(cb.lower(c.get("title")), literal), 0),
                                cb.gt(cb.locate(cb.lower(c.get("description")), literal), 0)));
            }
            return cb.and(terms.toArray(Predicate[]::new));
        };
    }
}
