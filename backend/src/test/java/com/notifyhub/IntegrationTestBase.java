package com.notifyhub;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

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
import java.util.UUID;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.RabbitMQContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Shared setup for every integration test. Needs Docker running.
 *
 * All integration tests extend this class so they share ONE Spring context and one set of
 * containers. That matters: a second cached context would start a second set of RabbitMQ
 * consumers competing for the same queues.
 */
@SpringBootTest
@ActiveProfiles({"api", "worker"})
@TestPropertySource(properties = {
        // Fast retries so tests finish in seconds: attempt 1, wait 200ms, attempt 2, wait 300ms, attempt 3.
        "notifyhub.retry.max-attempts=3",
        "notifyhub.retry.delays=200ms,300ms",
        // Lets the webhook tests call a local test server.
        "notifyhub.webhook.allow-insecure=true",
        "notifyhub.webhook.allow-private-addresses=true",
        // The mocked JavaMailSender is not a JavaMailSenderImpl, so Actuator's mail health check
        // would fail to start ("Beans must not be empty").
        "management.health.mail.enabled=false"
})
abstract class IntegrationTestBase {

    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");
    static final RabbitMQContainer RABBIT = new RabbitMQContainer("rabbitmq:3.13-management");
    static final GenericContainer<?> REDIS =
            new GenericContainer<>(DockerImageName.parse("redis:7")).withExposedPorts(6379);

    static {
        POSTGRES.start();
        RABBIT.start();
        REDIS.start();
    }

    @DynamicPropertySource
    static void containerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.rabbitmq.host", RABBIT::getHost);
        registry.add("spring.rabbitmq.port", RABBIT::getAmqpPort);
        registry.add("spring.rabbitmq.username", RABBIT::getAdminUsername);
        registry.add("spring.rabbitmq.password", RABBIT::getAdminPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    }

    @MockitoBean
    protected JavaMailSender mailSender;

    @Autowired protected TenantService tenantService;
    @Autowired protected TemplateService templateService;
    @Autowired protected NotificationService notificationService;
    @Autowired protected NotificationRepository notificationRepository;
    @Autowired protected DeliveryAttemptRepository attemptRepository;

    protected record Fixture(UUID tenantId, UUID emailTemplateId) {
    }

    protected Fixture newTenantWithEmailTemplate() {
        TenantService.CreatedTenant tenant = tenantService.createTenant("Test Tenant");
        Template template = templateService.create(tenant.tenantId(),
                new CreateTemplateRequest("welcome", Channel.EMAIL, "Hi {{name}}", "Stall {{stall}} confirmed"));
        return new Fixture(tenant.tenantId(), template.getId());
    }

    protected String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@example.com";
    }

    protected CreateNotificationRequest emailRequest(Fixture fixture, String recipient) {
        return new CreateNotificationRequest(Channel.EMAIL, recipient, fixture.emailTemplateId(),
                Map.of("name", "Nimal", "stall", "B12"));
    }

    protected Notification queueEmail(Fixture fixture, String recipient) {
        return notificationService.create(fixture.tenantId(), emailRequest(fixture, recipient));
    }

    protected void awaitStatus(UUID notificationId, NotificationStatus expected) {
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertEquals(expected, statusOf(notificationId)));
    }

    private Object statusOf(UUID notificationId) {
        Notification notification = notificationRepository.findById(notificationId).orElseThrow();
        try {
            var statusField = notification.getClass().getDeclaredField("status");
            statusField.setAccessible(true);
            return statusField.get(notification);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Notification status field is unavailable", exception);
        }
    }

    protected List<DeliveryAttempt> attemptsOf(UUID notificationId) {
        return attemptRepository.findByNotificationIdOrderByAttemptedAtAsc(notificationId);
    }

    /** Emails the mock mail sender received for one recipient (other tests may run deliveries too). */
    protected List<SimpleMailMessage> mailsSentTo(String recipient) {
        return Mockito.mockingDetails(mailSender).getInvocations().stream()
                .filter(invocation -> invocation.getMethod().getName().equals("send"))
                .map(invocation -> invocation.getArguments().length > 0 ? invocation.getArguments()[0] : null)
                .filter(argument -> argument instanceof SimpleMailMessage)
                .map(argument -> (SimpleMailMessage) argument)
                .filter(mail -> mail.getTo() != null && mail.getTo().length > 0 && recipient.equals(mail.getTo()[0]))
                .toList();
    }
}