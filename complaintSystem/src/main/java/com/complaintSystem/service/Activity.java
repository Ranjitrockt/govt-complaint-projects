package com.complaintSystem.service;

import com.complaintSystem.model.*;
import com.complaintSystem.repo.*;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.List;

@Component
@RequiredArgsConstructor
class Activity {
    private final EventRepository events;
    private final NoticeRepository notices;
    private final UserRepository users;
    private final Clock clock;

    void record(Complaint complaint, String actor, String action, String note) {
        var event = new Event();
        event.setComplaint(complaint);
        event.setActor(actor);
        event.setAction(action);
        event.setNote(note);
        event.setCreatedAt(clock.instant());
        complaint.setUpdatedAt(event.getCreatedAt());
        events.save(event);
    }

    void notify(User recipient, Complaint complaint, String message) {
        var notice = new Notice();
        notice.setUser(recipient);
        notice.setComplaint(complaint);
        notice.setMessage("Complaint #" + complaint.getId() + ": " + message);
        notice.setCreatedAt(clock.instant());
        notices.save(notice);
    }

    void admins(Complaint complaint, String message) {
        users.findByRoleOrderById(Role.ADMIN).forEach(user -> notify(user, complaint, message));
    }

    List<User> team(Complaint c, Role role) {
        return users.findByDepartmentIdAndDistrictIgnoreCaseAndRoleOrderById(
                c.getDepartment().getId(), c.getDistrict(), role);
    }
}
