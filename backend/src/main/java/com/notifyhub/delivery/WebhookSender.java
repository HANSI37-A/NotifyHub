package com.notifyhub.delivery;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.notifyhub.config.WebhookProperties;
import com.notifyhub.notification.Channel;
import com.notifyhub.notification.Notification;
import com.notifyhub.webhook.HmacSigner;
import com.notifyhub.webhook.SsrfGuard;
import com.notifyhub.webhook.UnsafeUrlException;
import com.notifyhub.webhook.WebhookEndpoint;
import com.notifyhub.webhook.WebhookEndpointRepository;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Delivers a notification as a signed JSON POST. The recipient of a WEBHOOK notification is an endpoint id. */
@Component
@Profile("worker")
public class WebhookSender implements ChannelSender {

    private final WebhookEndpointRepository endpoints;
    private final SsrfGuard ssrfGuard;
    private final HmacSigner signer;
    private final ObjectMapper objectMapper;
    private final WebhookProperties properties;
    private final HttpClient client;

    public WebhookSender(WebhookEndpointRepository endpoints, SsrfGuard ssrfGuard, HmacSigner signer,
                         ObjectMapper objectMapper, WebhookProperties properties) {
        this.endpoints = endpoints;
        this.ssrfGuard = ssrfGuard;
        this.signer = signer;
        this.objectMapper = objectMapper;
        this.properties = properties;
        this.client = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(properties.timeout())
                .followRedirects(HttpClient.Redirect.NEVER)   // a redirect could point at an internal address
                .build();
    }

    @Override
    public Channel channel() {
        return Channel.WEBHOOK;
    }

    @Override
    public void send(Notification notification, RenderedMessage message) {
        UUID endpointId;
        try {
            endpointId = UUID.fromString(notification.getRecipient());
        } catch (IllegalArgumentException e) {
            throw new DeliveryException("Recipient is not a valid webhook endpoint id");
        }
        WebhookEndpoint endpoint = endpoints.findByIdAndTenantIdAndActiveTrue(endpointId, notification.getTenantId())
                .orElseThrow(() -> new DeliveryException("Webhook endpoint not found or inactive"));

        URI uri;
        try {
            uri = ssrfGuard.parse(endpoint.getUrl());
            ssrfGuard.assertPublicHost(uri);
        } catch (UnsafeUrlException e) {
            throw new DeliveryException("Blocked webhook URL: " + e.getMessage(), e);
        }

        String body = buildBody(notification, message);
        long timestamp = Instant.now().getEpochSecond();
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(properties.timeout())
                .header("Content-Type", "application/json")
                .header("User-Agent", "NotifyHub/0.2")
                .header("X-NotifyHub-Notification-Id", notification.getId().toString())
                .header("X-NotifyHub-Signature", signer.header(endpoint.getSecret(), timestamp, body))
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        try {
            HttpResponse<Void> response = client.send(request, HttpResponse.BodyHandlers.discarding());
            int status = response.statusCode();
            if (status < 200 || status >= 300) {
                throw new DeliveryException("Webhook returned HTTP " + status);
            }
        } catch (IOException e) {
            throw new DeliveryException("Webhook request failed: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new DeliveryException("Webhook request was interrupted", e);
        }
    }

    private String buildBody(Notification notification, RenderedMessage message) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("notificationId", notification.getId().toString());
        payload.put("subject", message.subject());
        payload.put("body", message.body());
        payload.put("variables", notification.getPayload());
        payload.put("createdAt", notification.getCreatedAt().toString());
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new DeliveryException("Could not build the webhook payload", e);
        }
    }
}
