package com.notifyhub.notification;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Map;
import java.util.UUID;

public record CreateNotificationRequest(
        @NotNull Channel channel,
        @NotBlank @Size(max = 255) String recipient,
        @NotNull UUID templateId,
        Map<String, Object> variables) {
}
