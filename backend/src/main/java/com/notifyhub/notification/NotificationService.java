package com.notifyhub.notification;

import com.notifyhub.common.BadRequestException;
import com.notifyhub.common.ConflictException;
import com.notifyhub.common.NotFoundException;
import com.notifyhub.messaging.NotificationCreatedEvent;
import com.notifyhub.messaging.NotificationMessage;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {

    private static final int MAX_IDEMPOTENCY_KEY_LENGTH = 100;

    private final NotificationRepository notificationRepository;
    private final DeliveryAttemptRepository attemptRepository;
    private final NotificationWriter writer;
    private final ApplicationEventPublisher events;

    public NotificationService(NotificationRepository notificationRepository,
                               DeliveryAttemptRepository attemptRepository,
                               NotificationWriter writer,
                               ApplicationEventPublisher events) {
        this.notificationRepository = notificationRepository;
        this.attemptRepository = attemptRepository;
        this.writer = writer;
        this.events = events;
    }

    public record CreateResult(Notification notification, boolean created) {
    }

    /** Convenience for callers that do not use idempotency keys. */
    public Notification create(UUID tenantId, CreateNotificationRequest request) {
        return create(tenantId, request, null).notification();
    }

    /**
     * Creates a notification. With an idempotency key, repeating the same request returns the
     * original notification (created = false) instead of creating a second one.
     *
     * Deliberately NOT @Transactional: each repository call below runs in its own transaction,
     * which is what lets us recover cleanly from a unique-index race.
     */
    public CreateResult create(UUID tenantId, CreateNotificationRequest request, String rawKey) {
        String key = normalizeKey(rawKey);
        if (key == null) {
            return new CreateResult(writer.insert(tenantId, request, null), true);
        }

        Optional<Notification> existing = notificationRepository.findByTenantIdAndIdempotencyKey(tenantId, key);
        if (existing.isPresent()) {
            return new CreateResult(requireSameRequest(existing.get(), request), false);
        }
        try {
            return new CreateResult(writer.insert(tenantId, request, key), true);
        } catch (DataIntegrityViolationException e) {
            // Another request with the same key committed first. Return its notification.
            Notification winner = notificationRepository.findByTenantIdAndIdempotencyKey(tenantId, key)
                    .orElseThrow(() -> e);
            return new CreateResult(requireSameRequest(winner, request), false);
        }
    }

    /** Puts a FAILED notification back on the queue for a fresh round of attempts. */
    @Transactional
    public Notification replay(UUID tenantId, UUID id) {
        Notification notification = notificationRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new NotFoundException("Notification not found"));
        if (notification.getStatus() != NotificationStatus.FAILED) {
            throw new ConflictException("Only FAILED notifications can be replayed (current status: "
                    + notification.getStatus() + ")");
        }
        notification.setAttemptCount(0);
        notification.setStatus(NotificationStatus.QUEUED);
        notification = notificationRepository.save(notification);
        events.publishEvent(new NotificationCreatedEvent(new NotificationMessage(
                notification.getId(), tenantId, notification.getChannel().routingKey(), 1)));
        return notification;
    }

    @Transactional(readOnly = true)
    public NotificationDetailResponse getDetail(UUID tenantId, UUID id) {
        Notification notification = notificationRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new NotFoundException("Notification not found"));
        List<NotificationDetailResponse.AttemptResponse> attempts =
                attemptRepository.findByNotificationIdOrderByAttemptedAtAsc(id).stream()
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

    private String normalizeKey(String rawKey) {
        if (rawKey == null) {
            return null;
        }
        String key = rawKey.trim();
        if (key.isEmpty()) {
            throw new BadRequestException("Idempotency-Key must not be blank");
        }
        if (key.length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
            throw new BadRequestException("Idempotency-Key must be at most " + MAX_IDEMPOTENCY_KEY_LENGTH + " characters");
        }
        return key;
    }

    /** The same key must always mean the same request. Reusing it for different data is a client bug. */
    private Notification requireSameRequest(Notification existing, CreateNotificationRequest request) {
        boolean same = existing.getChannel() == request.channel()
                && existing.getRecipient().equals(request.recipient().trim())
                && request.templateId().equals(existing.getTemplateId());
        if (!same) {
            throw new ConflictException("This Idempotency-Key was already used with a different request");
        }
        return existing;
    }
}
