package com.notifyhub.webhook;

import java.util.UUID;

/** Used for listings. The signing secret is never shown again after creation. */
public record WebhookEndpointResponse(UUID id, String url, boolean active) {

    public static WebhookEndpointResponse from(WebhookEndpoint endpoint) {
        return new WebhookEndpointResponse(endpoint.getId(), endpoint.getUrl(), endpoint.isActive());
    }
}
