package com.notifyhub.messaging;

import java.util.UUID;

/** The small message put on the queue. The worker loads the full details from PostgreSQL. */
public record NotificationMessage(UUID notificationId, UUID tenantId, String channel, int attempt) {
}
