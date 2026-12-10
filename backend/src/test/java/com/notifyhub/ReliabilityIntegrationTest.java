package com.notifyhub;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

import com.notifyhub.common.ConflictException;
import com.notifyhub.config.RabbitConfig;
import com.notifyhub.messaging.StuckNotificationSweeper;
import com.notifyhub.notification.Channel;
import com.notifyhub.notification.DeliveryAttempt;
import com.notifyhub.notification.Notification;
import com.notifyhub.notification.NotificationStatus;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;

class ReliabilityIntegrationTest extends IntegrationTestBase {

    @Autowired RabbitTemplate rabbitTemplate;
    @Autowired RabbitAdmin rabbitAdmin;
    @Autowired StuckNotificationSweeper sweeper;

    @BeforeEach
    void emptyDeadLetterQueue() {
        rabbitAdmin.purgeQueue(RabbitConfig.DLQ);
    }

    @Test
    void failedAttemptIsRetriedAndThenSucceeds() {
        Fixture fixture = newTenantWithEmailTemplate();
        String recipient = uniqueEmail();
        AtomicInteger calls = new AtomicInteger();
        // The mail server fails on the first call for this recipient only.
        doAnswer(invocation -> {
            SimpleMailMessage mail = invocation.getArgument(0);
            if (recipient.equals(mail.getTo()[0]) && calls.incrementAndGet() == 1) {
                throw new MailSendException("smtp temporarily down");
            }
            return null;
        }).when(mailSender).send(any(SimpleMailMessage.class));

        Notification notification = queueEmail(fixture, recipient);
        awaitStatus(notification.getId(), NotificationStatus.SENT);

        Notification saved = notificationRepository.findById(notification.getId()).orElseThrow();
        assertEquals(2, saved.getAttemptCount());
        List<DeliveryAttempt> attempts = attemptsOf(notification.getId());
        assertEquals(2, attempts.size());
        assertEquals("FAILED", attempts.get(0).getStatus());
        assertTrue(attempts.get(0).getErrorMessage().contains("smtp temporarily down"));
        assertEquals("SUCCESS", attempts.get(1).getStatus());
    }

    @Test
    void exhaustedRetriesEndInTheDeadLetterQueueAndCanBeReplayed() {
        Fixture fixture = newTenantWithEmailTemplate();
        String recipient = uniqueEmail();
        doAnswer(invocation -> {
            SimpleMailMessage mail = invocation.getArgument(0);
            if (recipient.equals(mail.getTo()[0])) {
                throw new MailSendException("smtp is down");
            }
            return null;
        }).when(mailSender).send(any(SimpleMailMessage.class));

        Notification notification = queueEmail(fixture, recipient);
        awaitStatus(notification.getId(), NotificationStatus.FAILED);

        assertEquals(3, notificationRepository.findById(notification.getId()).orElseThrow().getAttemptCount());
        List<DeliveryAttempt> failedAttempts = attemptsOf(notification.getId());
        assertEquals(3, failedAttempts.size());
        failedAttempts.forEach(attempt -> assertEquals("FAILED", attempt.getStatus()));
        assertTrue(deadLetterQueueContains(notification.getId()), "message should be in the dead-letter queue");

        // The mail server recovers; replay the notification.
        Mockito.reset(mailSender);
        Notification replayed = notificationService.replay(fixture.tenantId(), notification.getId());
        assertEquals(NotificationStatus.QUEUED, replayed.getStatus());
        awaitStatus(notification.getId(), NotificationStatus.SENT);

        List<DeliveryAttempt> allAttempts = attemptsOf(notification.getId());
        assertEquals(4, allAttempts.size());
        assertEquals("SUCCESS", allAttempts.get(3).getStatus());

        // A notification that is no longer FAILED cannot be replayed again.
        assertThrows(ConflictException.class,
                () -> notificationService.replay(fixture.tenantId(), notification.getId()));
    }

    @Test
    void sweeperRepublishesNotificationsStuckInQueued() {
        Fixture fixture = newTenantWithEmailTemplate();
        String recipient = uniqueEmail();

        // Simulates "saved to the database but never published to RabbitMQ".
        Notification stuck = new Notification();
        stuck.setTenantId(fixture.tenantId());
        stuck.setChannel(Channel.EMAIL);
        stuck.setRecipient(recipient);
        stuck.setTemplateId(fixture.emailTemplateId());
        stuck.setPayload(new HashMap<>(java.util.Map.of("name", "Nimal", "stall", "B12")));
        stuck.setStatus(NotificationStatus.QUEUED);
        stuck.setUpdatedAt(Instant.now().minusSeconds(600));
        stuck = notificationRepository.save(stuck);

        sweeper.sweepOnce();

        awaitStatus(stuck.getId(), NotificationStatus.SENT);
        assertEquals(1, mailsSentTo(recipient).size());
    }

    private boolean deadLetterQueueContains(UUID notificationId) {
        long deadline = System.currentTimeMillis() + 10_000;
        while (System.currentTimeMillis() < deadline) {
            Message message = rabbitTemplate.receive(RabbitConfig.DLQ, 1_000);
            if (message != null
                    && new String(message.getBody(), StandardCharsets.UTF_8).contains(notificationId.toString())) {
                return true;
            }
        }
        return false;
    }
}
