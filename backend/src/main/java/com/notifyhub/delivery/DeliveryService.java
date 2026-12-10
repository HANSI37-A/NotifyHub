package com.notifyhub.delivery;

import com.notifyhub.messaging.NotificationMessage;
import com.notifyhub.messaging.NotificationPublisher;
import com.notifyhub.messaging.RetryPolicy;
import com.notifyhub.metrics.NotificationMetrics;
import com.notifyhub.notification.Channel;
import com.notifyhub.notification.DeliveryAttempt;
import com.notifyhub.notification.DeliveryAttemptRepository;
import com.notifyhub.notification.Notification;
import com.notifyhub.notification.NotificationRepository;
import com.notifyhub.notification.NotificationStatus;
import com.notifyhub.template.Template;
import com.notifyhub.template.TemplateRenderer;
import com.notifyhub.template.TemplateRepository;
import java.time.Duration;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/**
 * Delivers one notification and decides what happens when it fails:
 * retry later through a TTL queue, or give up and dead-letter it.
 */
@Service
@Profile("worker")
public class DeliveryService {

    private static final Logger log = LoggerFactory.getLogger(DeliveryService.class);
    private static final int MAX_ERROR_LENGTH = 1000;

    private final NotificationRepository notificationRepository;
    private final DeliveryAttemptRepository attemptRepository;
    private final TemplateRepository templateRepository;
    private final TemplateRenderer renderer;
    private final RetryPolicy retryPolicy;
    private final NotificationPublisher publisher;
    private final NotificationMetrics metrics;
    private final Map<Channel, ChannelSender> senders = new EnumMap<>(Channel.class);

    public DeliveryService(NotificationRepository notificationRepository,
                           DeliveryAttemptRepository attemptRepository,
                           TemplateRepository templateRepository,
                           TemplateRenderer renderer,
                           RetryPolicy retryPolicy,
                           NotificationPublisher publisher,
                           NotificationMetrics metrics,
                           List<ChannelSender> channelSenders) {
        this.notificationRepository = notificationRepository;
        this.attemptRepository = attemptRepository;
        this.templateRepository = templateRepository;
        this.renderer = renderer;
        this.retryPolicy = retryPolicy;
        this.publisher = publisher;
        this.metrics = metrics;
        channelSenders.forEach(sender -> senders.put(sender.channel(), sender));
    }

    public void process(UUID notificationId) {
        Notification notification = notificationRepository.findById(notificationId).orElse(null);
        if (notification == null) {
            log.warn("Notification {} not found, ignoring message", notificationId);
            return;
        }
        // RabbitMQ delivers at least once, so stale or duplicate messages can arrive.
        if (notification.getStatus() == NotificationStatus.SENT
                || notification.getStatus() == NotificationStatus.FAILED) {
            log.info("Notification {} is already {}, skipping", notificationId, notification.getStatus());
            return;
        }

        MDC.put("notificationId", notificationId.toString());
        MDC.put("tenantId", notification.getTenantId().toString());
        try {
            attempt(notification);
        } finally {
            MDC.remove("notificationId");
            MDC.remove("tenantId");
        }
    }

    private void attempt(Notification notification) {
        UUID notificationId = notification.getId();
        int attemptNo = notification.getAttemptCount() + 1;
        notification.setStatus(NotificationStatus.PROCESSING);
        notification.setAttemptCount(attemptNo);
        notificationRepository.save(notification);

        long started = System.nanoTime();
        try {
            Template template = templateRepository.findById(notification.getTemplateId())
                    .orElseThrow(() -> new DeliveryException("Template no longer exists"));
            RenderedMessage message = new RenderedMessage(
                    renderer.render(template.getSubject(), notification.getPayload()),
                    renderer.render(template.getBody(), notification.getPayload()));

            ChannelSender sender = senders.get(notification.getChannel());
            if (sender == null) {
                throw new DeliveryException("No sender configured for channel " + notification.getChannel());
            }
            sender.send(notification, message);

            notification.setStatus(NotificationStatus.SENT);
            notificationRepository.save(notification);
            recordAttempt(notificationId, attemptNo, "SUCCESS", null);
            metrics.delivered(notification.getChannel(), true, elapsed(started));
            log.info("Notification sent on attempt {}", attemptNo);
        } catch (Exception e) {
            metrics.delivered(notification.getChannel(), false, elapsed(started));
            recordAttempt(notificationId, attemptNo, "FAILED", e.getMessage());
            log.warn("Attempt {} failed: {}", attemptNo, e.getMessage());
            handleFailure(notification, attemptNo);
        }
    }

    private void handleFailure(Notification notification, int attemptNo) {
        Channel channel = notification.getChannel();
        if (retryPolicy.shouldRetry(attemptNo)) {
            Duration delay = retryPolicy.delayAfter(attemptNo);
            notification.setStatus(NotificationStatus.RETRYING);
            notificationRepository.save(notification);
            publisher.publishRetry(messageFor(notification, attemptNo + 1), delay);
            metrics.retried(channel);
            log.info("Retry scheduled in {}", delay);
        } else {
            notification.setStatus(NotificationStatus.FAILED);
            notificationRepository.save(notification);
            publisher.publishDeadLetter(messageFor(notification, attemptNo));
            metrics.deadLettered(channel);
            log.warn("Giving up after {} attempts; moved to the dead-letter queue", attemptNo);
        }
    }

    private NotificationMessage messageFor(Notification notification, int nextAttempt) {
        return new NotificationMessage(notification.getId(), notification.getTenantId(),
                notification.getChannel().routingKey(), nextAttempt);
    }

    private Duration elapsed(long startedNanos) {
        return Duration.ofNanos(System.nanoTime() - startedNanos);
    }

    private void recordAttempt(UUID notificationId, int attemptNo, String status, String error) {
        DeliveryAttempt attempt = new DeliveryAttempt();
        attempt.setNotificationId(notificationId);
        attempt.setAttemptNo(attemptNo);
        attempt.setStatus(status);
        if (error != null) {
            attempt.setErrorMessage(error.length() > MAX_ERROR_LENGTH ? error.substring(0, MAX_ERROR_LENGTH) : error);
        }
        attemptRepository.save(attempt);
    }
}
