package com.complaintSystem.service;

import com.complaintSystem.repo.NoticeRepository;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.mail.*;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("prod")
@ConditionalOnProperty(name = "spring.mail.host")
@Slf4j
public class MailDelivery {
    private final NoticeRepository notices;
    private final JavaMailSender mail;
    private final String from;

    public MailDelivery(
            NoticeRepository notices, JavaMailSender mail, @Value("${app.mail-from}") String from) {
        if (from.isBlank()) throw new IllegalStateException("MAIL_FROM must be set with SMTP.");
        this.notices = notices;
        this.mail = mail;
        this.from = from;
    }

    // Sending is separated from the business transaction so an SMTP outage cannot lose a complaint.
    @Scheduled(fixedDelayString = "PT1M", initialDelayString = "PT20S")
    @Transactional
    public void sendPending() {
        for (var n : notices.findFirst20BySentFalseAndAttemptsLessThanOrderById(5)) {
            n.setAttempts(n.getAttempts() + 1);
            try {
                var message = new SimpleMailMessage();
                message.setFrom(from);
                message.setTo(n.getUser().getEmail());
                message.setSubject("JanSeva update #" + n.getComplaint().getId());
                message.setText(n.getMessage() + "\nSign in to JanSeva to see the timeline.");
                mail.send(message);
                n.setSent(true);
            } catch (MailException e) {
                log.warn("Notification {} failed on attempt {}", n.getId(), n.getAttempts());
            }
        }
    }
}
