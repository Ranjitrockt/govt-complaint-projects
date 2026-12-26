package com.complaintSystem.service;

import com.complaintSystem.model.*;
import com.complaintSystem.repo.ComplaintRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.temporal.ChronoUnit;

@Service
@RequiredArgsConstructor
public class EscalationService {
    private final ComplaintRepository complaints;
    private final Activity activity;
    private final Clock clock;

    @Scheduled(fixedDelayString = "${app.escalation-delay:PT10M}", initialDelayString = "PT1M")
    @Transactional
    public void run() {
        var now = clock.instant();
        var day7 = now.minus(7, ChronoUnit.DAYS);
        var day15 = now.minus(15, ChronoUnit.DAYS);
        for (Long id : complaints.overdue(day7, day15, PageRequest.of(0, 200))) {
            var c = complaints.lockById(id).orElseThrow();
            if (c.getStatus() == Status.RESOLVED) continue;
            if (c.getEscalation() == 0 && !c.getCreatedAt().isAfter(day7)) {
                c.setEscalation(1);
                var seniors = activity.team(c, Role.SENIOR);
                if (seniors.isEmpty())
                    activity.admins(c, "No senior officer available for review.");
                for (var senior : seniors)
                    activity.notify(senior, c, "Seven days open. Review required.");
                activity.record(
                        c, "System", "ESCALATED_7", "Seven days open. Sent for senior review.");
                activity.notify(c.getUser(), c, "Sent for senior review.");
            }
            if (c.getEscalation() == 1 && !c.getCreatedAt().isAfter(day15)) {
                c.setEscalation(2);
                activity.admins(c, "Fifteen days open. District administrator review required.");
                activity.record(
                        c, "System", "ESCALATED_15", "Fifteen days open. Sent to administration.");
                activity.notify(c.getUser(), c, "Sent for administrator review.");
            }
        }
    }
}
