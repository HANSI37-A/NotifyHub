package com.notifyhub;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

import com.notifyhub.notification.Channel;
import com.notifyhub.notification.CreateNotificationRequest;
import com.notifyhub.notification.DeliveryAttempt;
import com.notifyhub.notification.DeliveryAttemptRepository;
import com.notifyhub.notification.Notification;
import com.notifyhub.notification.NotificationRepository;
import com.notifyhub.notification.NotificationService;
import com.notifyhub.notification.NotificationStatus;
import com.notifyhub.template.CreateTemplateRequest;
import com.notifyhub.template.Template;
import com.notifyhub.template.TemplateService;
import com.notifyhub.tenant.TenantService;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.RabbitMQContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Needs Docker running. Starts real PostgreSQL and RabbitMQ containers. */
@SpringBootTest
@Testcontainers
@ActiveProfiles({"api", "worker"})
class NotificationFlowIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @Container
    @ServiceConnection
    static RabbitMQContainer rabbit = new RabbitMQContainer("rabbitmq:3.13-management");

    @MockitoBean
    JavaMailSender mailSender;

    @Autowired TenantService tenantService;
    @Autowired TemplateService templateService;
    @Autowired NotificationService notificationService;
    @Autowired NotificationRepository notificationRepository;
    @Autowired DeliveryAttemptRepository attemptRepository;

    @Test
    void emailNotificationIsDeliveredAndMarkedSent() {
        Notification notification = queueNotification();

        awaitStatus(notification, NotificationStatus.SENT);

        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(captor.capture());
        assertEquals("Hi Nimal", captor.getValue().getSubject());
        assertEquals("Stall B12 confirmed", captor.getValue().getText());

        List<DeliveryAttempt> attempts = attemptRepository.findByNotificationIdOrderByAttemptNoAsc(notification.getId());
        assertEquals(1, attempts.size());
        assertEquals("SUCCESS", attempts.get(0).getStatus());
    }

    @Test
    void failedDeliveryIsMarkedFailedWithTheError() {
        doThrow(new MailSendException("smtp is down")).when(mailSender).send(any(SimpleMailMessage.class));

        Notification notification = queueNotification();

        awaitStatus(notification, NotificationStatus.FAILED);

        List<DeliveryAttempt> attempts = attemptRepository.findByNotificationIdOrderByAttemptNoAsc(notification.getId());
        assertEquals(1, attempts.size());
        assertEquals("FAILED", attempts.get(0).getStatus());
    }

    private Notification queueNotification() {
        TenantService.CreatedTenant tenant = tenantService.createTenant("Test Tenant");
        Template template = templateService.create(tenant.tenantId(),
                new CreateTemplateRequest("welcome", Channel.EMAIL, "Hi {{name}}", "Stall {{stall}} confirmed"));
        return notificationService.create(tenant.tenantId(),
                new CreateNotificationRequest(Channel.EMAIL, "vendor@example.com", template.getId(),
                        Map.of("name", "Nimal", "stall", "B12")));
    }

    private void awaitStatus(Notification notification, NotificationStatus expected) {
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() ->
                assertEquals(expected,
                        notificationRepository.findById(notification.getId()).orElseThrow().getStatus()));
    }
}
