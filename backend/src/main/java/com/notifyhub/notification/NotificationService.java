package com.notifyhub.notification;

import com.notifyhub.common.BadRequestException;
import com.notifyhub.common.NotFoundException;
import com.notifyhub.messaging.NotificationCreatedEvent;
import com.notifyhub.messaging.NotificationMessage;
import com.notifyhub.template.Template;
import com.notifyhub.template.TemplateRepository;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final NotificationRepository notificationRepository;
    private final DeliveryAttemptRepository attemptRepository;
    private final TemplateRepository templateRepository;
    private final ApplicationEventPublisher events;

    public NotificationService(NotificationRepository notificationRepository,
                               DeliveryAttemptRepository attemptRepository,
                               TemplateRepository templateRepository,
                               ApplicationEventPublisher events) {
        this.notificationRepository = notificationRepository;
        this.attemptRepository = attemptRepository;
        this.templateRepository = templateRepository;
        this.events = events;
    }

    /**
     * Saves the notification as QUEUED. The RabbitMQ message is published by an AFTER_COMMIT
     * listener, so a worker can never receive an id whose row is not committed yet.
     */
    @Transactional
    public Notification create(UUID tenantId, CreateNotificationRequest request) {
        if (request.channel() != Channel.EMAIL) {
            throw new BadRequestException("Only the EMAIL channel is supported in this version");
        }
        if (!EMAIL.matcher(request.recipient().trim()).matches()) {
            throw new BadRequestException("recipient must be a valid email address");
        }
        Template template = templateRepository.findByIdAndTenantId(request.templateId(), tenantId)
                .orElseThrow(() -> new NotFoundException("Template not found"));
        if (template.getChannel() != request.channel()) {
            throw new BadRequestException("The template channel does not match the notification channel");
        }

        Notification notification = new Notification();
        notification.setTenantId(tenantId);
        notification.setChannel(request.channel());
        notification.setRecipient(request.recipient().trim());
        notification.setTemplateId(template.getId());
        notification.setPayload(request.variables() == null
                ? new HashMap<>() : new HashMap<>(request.variables()));
        notification.setStatus(NotificationStatus.QUEUED);
        notification = notificationRepository.save(notification);

        events.publishEvent(new NotificationCreatedEvent(new NotificationMessage(
                notification.getId(), tenantId, request.channel().routingKey(), 1)));
        return notification;
    }

    @Transactional(readOnly = true)
    public NotificationDetailResponse getDetail(UUID tenantId, UUID id) {
        Notification notification = notificationRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new NotFoundException("Notification not found"));
        List<NotificationDetailResponse.AttemptResponse> attempts =
                attemptRepository.findByNotificationIdOrderByAttemptNoAsc(id).stream()
                        .map(NotificationDetailResponse.AttemptResponse::from).toList();
        return new NotificationDetailResponse(NotificationResponse.from(notification), attempts);
    }

    @Transactional(readOnly = true)
    public Page<Notification> list(UUID tenantId, NotificationStatus status, Channel channel,
                                   int page, int size) {
        Specification<Notification> spec = (root, query, cb) -> cb.equal(root.get("tenantId"), tenantId);
        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        if (channel != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("channel"), channel));
        }
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        return notificationRepository.findAll(spec,
                PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt")));
    }
}
