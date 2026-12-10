package com.notifyhub;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.notifyhub.notification.DeliveryAttempt;
import com.notifyhub.notification.Notification;
import com.notifyhub.notification.NotificationStatus;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mail.SimpleMailMessage;

class DeliveryFlowIntegrationTest extends IntegrationTestBase {

    @Test
    void emailIsRenderedDeliveredAndMarkedSent() {
        Fixture fixture = newTenantWithEmailTemplate();
        String recipient = uniqueEmail();

        Notification notification = queueEmail(fixture, recipient);
        assertEquals(NotificationStatus.QUEUED, notification.getStatus());

        awaitStatus(notification.getId(), NotificationStatus.SENT);

        List<SimpleMailMessage> mails = mailsSentTo(recipient);
        assertEquals(1, mails.size());
        assertEquals("Hi Nimal", mails.get(0).getSubject());
        assertEquals("Stall B12 confirmed", mails.get(0).getText());

        List<DeliveryAttempt> attempts = attemptsOf(notification.getId());
        assertEquals(1, attempts.size());
        assertEquals("SUCCESS", attempts.get(0).getStatus());
    }
}
