package com.notifyhub.notification;

import java.time.Instant;
import java.util.UUID;

public record NotificationResponse(UUID id, Channel channel, String recipient, UUID templateId,
                                   NotificationStatus status, int attemptCount,
                                   Instant createdAt, Instant updatedAt) {

    public static NotificationResponse from(Notification n) {
        return new NotificationResponse(n.getId(), n.getChannel(), n.getRecipient(), n.getTemplateId(),
                n.getStatus(), n.getAttemptCount(), n.getCreatedAt(), n.getUpdatedAt());
    }
}
