package com.notifyhub.template;

import com.notifyhub.notification.Channel;
import java.time.Instant;
import java.util.UUID;

public record TemplateResponse(UUID id, String name, Channel channel, String subject, String body,
                               Instant createdAt) {

    public static TemplateResponse from(Template t) {
        return new TemplateResponse(t.getId(), t.getName(), t.getChannel(), t.getSubject(),
                t.getBody(), t.getCreatedAt());
    }
}
