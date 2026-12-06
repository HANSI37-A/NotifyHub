package com.notifyhub.template;

import com.notifyhub.notification.Channel;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateTemplateRequest(
        @NotBlank @Size(max = 120) String name,
        @NotNull Channel channel,
        @Size(max = 255) String subject,
        @NotBlank @Size(max = 20000) String body) {
}
