package com.notifyhub;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.notifyhub.common.NotFoundException;
import com.notifyhub.notification.Channel;
import com.notifyhub.notification.CreateNotificationRequest;
import com.notifyhub.notification.DeliveryAttempt;
import com.notifyhub.notification.Notification;
import com.notifyhub.notification.NotificationStatus;
import com.notifyhub.template.CreateTemplateRequest;
import com.notifyhub.template.Template;
import com.notifyhub.tenant.TenantService;
import com.notifyhub.webhook.HmacSigner;
import com.notifyhub.webhook.WebhookEndpointService;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class WebhookIntegrationTest extends IntegrationTestBase {

    record Received(String signature, String body) {
    }

    @Autowired WebhookEndpointService endpointService;
    @Autowired HmacSigner signer;

    private HttpServer server;
    private final List<Received> received = new CopyOnWriteArrayList<>();
    private final AtomicInteger calls = new AtomicInteger();

    @BeforeEach
    void startReceiver() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/hook", exchange -> {
            byte[] body = exchange.getRequestBody().readAllBytes();
            received.add(new Received(
                    exchange.getRequestHeaders().getFirst("X-NotifyHub-Signature"),
                    new String(body, StandardCharsets.UTF_8)));
            // The first call fails with HTTP 500, later calls succeed.
            int status = calls.incrementAndGet() == 1 ? 500 : 200;
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopReceiver() {
        server.stop(0);
    }

    @Test
    void signedWebhookIsDeliveredAfterOneRetry() {
        TenantService.CreatedTenant tenant = tenantService.createTenant("Webhook Tenant");
        String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/hook";
        WebhookEndpointService.CreatedEndpoint endpoint = endpointService.create(tenant.tenantId(), url);
        Template template = templateService.create(tenant.tenantId(),
                new CreateTemplateRequest("hook", Channel.WEBHOOK, "Booking {{stall}}", "Stall {{stall}} confirmed"));

        Notification notification = notificationService.create(tenant.tenantId(),
                new CreateNotificationRequest(Channel.WEBHOOK, endpoint.id().toString(), template.getId(),
                        Map.of("stall", "B12")));
        awaitStatus(notification.getId(), NotificationStatus.SENT);

        assertEquals(2, received.size(), "one failed call, then one successful retry");
        Received last = received.get(1);
        long now = Instant.now().getEpochSecond();
        assertTrue(signer.verify(endpoint.secret(), last.signature(), last.body(), 300, now));
        assertFalse(signer.verify("whsec_wrong", last.signature(), last.body(), 300, now));
        assertTrue(last.body().contains(notification.getId().toString()));
        assertTrue(last.body().contains("Stall B12 confirmed"));

        List<DeliveryAttempt> attempts = attemptsOf(notification.getId());
        assertEquals(2, attempts.size());
        assertEquals("FAILED", attempts.get(0).getStatus());
        assertTrue(attempts.get(0).getErrorMessage().contains("500"));
        assertEquals("SUCCESS", attempts.get(1).getStatus());
    }

    @Test
    void notificationToAnUnregisteredEndpointIsRejected() {
        TenantService.CreatedTenant tenant = tenantService.createTenant("Webhook Tenant 2");
        Template template = templateService.create(tenant.tenantId(),
                new CreateTemplateRequest("hook", Channel.WEBHOOK, "x", "y"));

        assertThrows(NotFoundException.class, () -> notificationService.create(tenant.tenantId(),
                new CreateNotificationRequest(Channel.WEBHOOK, UUID.randomUUID().toString(),
                        template.getId(), Map.of())));
    }
}
