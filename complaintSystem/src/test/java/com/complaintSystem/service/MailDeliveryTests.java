package com.complaintSystem.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.complaintSystem.model.*;
import com.complaintSystem.repo.NoticeRepository;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import java.util.List;

class MailDeliveryTests {
    @Test
    void failedNoticeCanBeRetriedWithoutResendingSuccessfulNotices() {
        var notices = mock(NoticeRepository.class);
        var sender = mock(JavaMailSender.class);
        var delivery = new MailDelivery(notices, sender, "updates@example.test");
        var citizen = new User();
        citizen.setEmail("citizen@example.test");
        var complaint = new Complaint();
        complaint.setId(42L);
        var first = notice(citizen, complaint, "Submitted");
        var second = notice(citizen, complaint, "In progress");
        when(notices.findFirst20BySentFalseAndAttemptsLessThanOrderById(5))
                .thenReturn(List.of(first, second))
                .thenReturn(List.of(first));
        doThrow(new MailSendException("Temporary outage"))
                .doNothing()
                .when(sender)
                .send(any(SimpleMailMessage.class));

        delivery.sendPending();
        assertFalse(first.isSent());
        assertEquals(1, first.getAttempts());
        assertTrue(second.isSent());

        delivery.sendPending();
        assertTrue(first.isSent());
        assertEquals(2, first.getAttempts());
        assertEquals(1, second.getAttempts());
        var messages = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender, times(3)).send(messages.capture());
        var retry = messages.getValue();
        assertArrayEquals(new String[] {"citizen@example.test"}, retry.getTo());
        assertEquals("updates@example.test", retry.getFrom());
        assertEquals("JanSeva update #42", retry.getSubject());
        assertTrue(retry.getText().contains("Submitted"));
    }

    private Notice notice(User citizen, Complaint complaint, String message) {
        var notice = new Notice();
        notice.setUser(citizen);
        notice.setComplaint(complaint);
        notice.setMessage(message);
        return notice;
    }
}
