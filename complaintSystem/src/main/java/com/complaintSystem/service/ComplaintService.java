package com.complaintSystem.service;

import static com.complaintSystem.model.Role.*;
import static com.complaintSystem.model.Status.*;

import static org.springframework.http.HttpStatus.*;

import com.complaintSystem.api.Api.*;
import com.complaintSystem.model.*;
import com.complaintSystem.repo.*;

import lombok.RequiredArgsConstructor;

import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.util.*;

@Service
@RequiredArgsConstructor
@Transactional
public class ComplaintService {
    private final Accounts accounts;
    private final Access access;
    private final Activity activity;
    private final Clock clock;
    private final ComplaintRepository complaints;
    private final DepartmentRepository departments;
    private final UserRepository users;
    private final EventRepository events;
    private final RatingRepository ratings;
    private final AttachmentRepository attachments;
    private final NoticeRepository notices;

    public Ticket create(NewComplaint input) {
        User citizen = accounts.current(CITIZEN);
        Department department =
                departments
                        .findByCode(input.category().strip().toUpperCase(Locale.ROOT))
                        .orElseThrow(
                                () ->
                                        new ResponseStatusException(
                                                BAD_REQUEST,
                                                "Select a category from /api/departments."));
        Complaint c = new Complaint();
        c.setTitle(input.title().strip());
        c.setDescription(input.description().strip());
        c.setDistrict(input.district().strip());
        c.setUser(citizen);
        c.setDepartment(department);
        c.setStatus(PENDING);
        c.setCreatedAt(clock.instant());
        c.setUpdatedAt(c.getCreatedAt());
        complaints.save(c);
        activity.record(c, "Citizen", "SUBMITTED", "Routed to " + department.getName() + ".");
        activity.notify(citizen, c, "Submitted to " + department.getName() + ".");
        // Stable order and ticket ID provide round-robin routing without a shared counter.
        var officers = activity.team(c, OFFICER);
        if (officers.isEmpty()) {
            activity.admins(
                    c, "No matching officer in " + c.getDistrict() + ". Assignment required.");
        } else {
            setOfficer(c, officers.get(Math.floorMod(c.getId() - 1, officers.size())), "System");
        }
        return Ticket.of(c);
    }

    private void setOfficer(Complaint c, User officer, String actor) {
        c.setOfficer(officer);
        activity.record(c, actor, "ASSIGNED", "Assigned to " + officer.getName() + ".");
        activity.notify(officer, c, "Assigned to you.");
    }

    public Ticket assign(long id, Assignment body) {
        var admin = accounts.current(ADMIN);
        var c = access.get(id, admin, true);
        if (c.getStatus() == RESOLVED)
            throw new ResponseStatusException(CONFLICT, "Complaint already resolved.");
        User officer =
                users.findById(body.officerId())
                        .orElseThrow(
                                () -> new ResponseStatusException(NOT_FOUND, "Officer not found."));
        if (officer.getRole() != OFFICER || !Access.matches(officer, c))
            throw new ResponseStatusException(
                    BAD_REQUEST, "Select an officer in the same department and district.");
        setOfficer(c, officer, "Admin");
        return Ticket.of(c);
    }

    @Transactional(readOnly = true)
    public Results list(Status status, Long departmentId, String search, int page, int size) {
        if (size < 1
                || size > 50
                || page < 0
                || page > 1_000_000
                || (search != null && search.length() > 150))
            throw new ResponseStatusException(
                    BAD_REQUEST,
                    "Use page 0 or higher, size 1–50 and a search up to 150 characters.");
        var filter = access.visible(accounts.current(), status, departmentId, search);
        var data =
                complaints.findAll(
                        filter,
                        PageRequest.of(page, size, Sort.by("createdAt", "id").descending()));
        return new Results(
                data.map(Ticket::of).getContent(),
                page,
                size,
                data.getTotalElements(),
                data.getTotalPages());
    }

    @Transactional(readOnly = true)
    public Detail detail(long id) {
        Complaint c = access.get(id, accounts.current(), false);
        var history =
                events.findByComplaintIdOrderById(id).stream()
                        .map(
                                e ->
                                        new Entry(
                                                e.getActor(),
                                                e.getAction(),
                                                e.getNote(),
                                                e.getCreatedAt()))
                        .toList();
        var files = attachments.findByComplaintIdOrderById(id).stream().map(FileInfo::of).toList();
        var rating =
                ratings.findByComplaintId(id)
                        .map(r -> new Feedback(r.getStars(), r.getFeedback()))
                        .orElse(null);
        return new Detail(Ticket.of(c), c.getDescription(), history, files, rating);
    }

    public Ticket change(long id, Transition body) {
        User actor = accounts.current(OFFICER, SENIOR, ADMIN);
        Complaint c = access.get(id, actor, true);
        boolean allowed =
                (c.getStatus() == PENDING && body.status() == IN_PROGRESS)
                        || (c.getStatus() == IN_PROGRESS && body.status() == RESOLVED);
        if (!allowed)
            throw new ResponseStatusException(
                    CONFLICT, "Expected PENDING → IN_PROGRESS → RESOLVED.");
        c.setStatus(body.status());
        activity.record(c, actor.getRole().name(), body.status().name(), body.note().strip());
        activity.notify(c.getUser(), c, "Status changed to " + body.status() + ".");
        return Ticket.of(c);
    }

    public Feedback rate(long id, Feedback body) {
        User owner = accounts.current(CITIZEN);
        Complaint c = access.get(id, owner, true);
        if (c.getStatus() != RESOLVED || ratings.findByComplaintId(id).isPresent())
            throw new ResponseStatusException(
                    CONFLICT, "Only resolved, unrated complaints can receive feedback.");
        var rating = new Rating();
        rating.setUser(owner);
        rating.setComplaint(c);
        rating.setStars(body.stars());
        rating.setFeedback(body.feedback().strip());
        ratings.save(rating);
        activity.record(c, "Citizen", "RATED", body.stars() + " out of 5 stars.");
        return body;
    }

    @Transactional(readOnly = true)
    public List<Notification> notifications() {
        return notices.findFirst50ByUserIdOrderByIdDesc(accounts.current().getId()).stream()
                .map(
                        n ->
                                new Notification(
                                        n.getId(),
                                        n.getComplaint().getId(),
                                        n.getMessage(),
                                        n.getCreatedAt()))
                .toList();
    }
}
