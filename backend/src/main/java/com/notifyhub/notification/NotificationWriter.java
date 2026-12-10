package com.notifyhub.notification;

import com.notifyhub.common.BadRequestException;
import com.notifyhub.common.NotFoundException;
import com.notifyhub.messaging.NotificationCreatedEvent;
import com.notifyhub.messaging.NotificationMessage;
import com.notifyhub.metrics.NotificationMetrics;
import com.notifyhub.template.Template;
import com.notifyhub.template.TemplateRepository;
import com.notifyhub.webhook.WebhookEndpointRepository;
import java.util.HashMap;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Inserts one notification in its own transaction. It lives in a separate bean from
 * NotificationService on purpose: if the insert violates the idempotency unique index, this
 * transaction rolls back cleanly and the caller can look the winner up in a fresh transaction.
 */
@Service
public class NotificationWriter {

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final NotificationRepository notificationRepository;
    private final TemplateRepository templateRepository;
    private final WebhookEndpointRepository webhookEndpointRepository;
    private final ApplicationEventPublisher events;
    private final NotificationMetrics metrics;

    public NotificationWriter(NotificationRepository notificationRepository,
                              TemplateRepository templateRepository,
                              WebhookEndpointRepository webhookEndpointRepository,
                              ApplicationEventPublisher events,
                              NotificationMetrics metrics) {
        this.notificationRepository = notificationRepository;
        this.templateRepository = templateRepository;
        this.webhookEndpointRepository = webhookEndpointRepository;
        this.events = events;
        this.metrics = metrics;
    }

    @Transactional
    public Notification insert(UUID tenantId, CreateNotificationRequest request, String idempotencyKey) {
        Channel channel = request.channel();
        if (!channel.isSupported()) {
            throw new BadRequestException("Only the EMAIL and WEBHOOK channels are supported");
        }
        String recipient = request.recipient().trim();
        validateRecipient(tenantId, channel, recipient);

        Template template = templateRepository.findByIdAndTenantId(request.templateId(), tenantId)
                .orElseThrow(() -> new NotFoundException("Template not found"));
        if (template.getChannel() != channel) {
            throw new BadRequestException("The template channel does not match the notification channel");
        }

        Notification notification = new Notification();
        notification.setTenantId(tenantId);
        notification.setChannel(channel);
        notification.setRecipient(recipient);
        notification.setTemplateId(template.getId());
        notification.setPayload(request.variables() == null
                ? new HashMap<>() : new HashMap<>(request.variables()));
        notification.setStatus(NotificationStatus.QUEUED);
        notification.setIdempotencyKey(idempotencyKey);
        // Flush now so a unique-index violation surfaces inside this method, not at commit time.
        notification = notificationRepository.saveAndFlush(notification);

        metrics.created(channel);
        events.publishEvent(new NotificationCreatedEvent(
                new NotificationMessage(notification.getId(), tenantId, channel.routingKey(), 1)));
        return notification;
    }

    private void validateRecipient(UUID tenantId, Channel channel, String recipient) {
        if (channel == Channel.EMAIL) {
            if (!EMAIL.matcher(recipient).matches()) {
                throw new BadRequestException("recipient must be a valid email address");
            }
            return;
        }
        // WEBHOOK: the recipient is the id of a registered webhook endpoint.
        UUID endpointId;
        try {
            endpointId = UUID.fromString(recipient);
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("For the WEBHOOK channel, recipient must be a webhook endpoint id");
        }
        webhookEndpointRepository.findByIdAndTenantIdAndActiveTrue(endpointId, tenantId)
                .orElseThrow(() -> new NotFoundException("Webhook endpoint not found"));
    }
}
