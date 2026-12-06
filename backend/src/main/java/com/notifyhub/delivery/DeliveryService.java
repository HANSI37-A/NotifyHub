package com.notifyhub.delivery;

import com.notifyhub.notification.Channel;
import com.notifyhub.notification.DeliveryAttempt;
import com.notifyhub.notification.DeliveryAttemptRepository;
import com.notifyhub.notification.Notification;
import com.notifyhub.notification.NotificationRepository;
import com.notifyhub.notification.NotificationStatus;
import com.notifyhub.template.Template;
import com.notifyhub.template.TemplateRenderer;
import com.notifyhub.template.TemplateRepository;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/**
 * Delivers one notification. Week 1 version: one attempt, then SENT or FAILED.
 * Week 2 replaces the failure branch with retries and the dead-letter queue.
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
    private final Map<Channel, ChannelSender> senders = new EnumMap<>(Channel.class);

    public DeliveryService(NotificationRepository notificationRepository,
                           DeliveryAttemptRepository attemptRepository,
                           TemplateRepository templateRepository,
                           TemplateRenderer renderer,
                           List<ChannelSender> channelSenders) {
        this.notificationRepository = notificationRepository;
        this.attemptRepository = attemptRepository;
        this.templateRepository = templateRepository;
        this.renderer = renderer;
        channelSenders.forEach(sender -> senders.put(sender.channel(), sender));
    }

    public void process(UUID notificationId) {
        Notification notification = notificationRepository.findById(notificationId).orElse(null);
        if (notification == null) {
            log.warn("Notification {} not found, ignoring message", notificationId);
            return;
        }
        if (notification.getStatus() == NotificationStatus.SENT) {
            // RabbitMQ delivers at least once, so the same message can arrive twice.
            log.info("Notification {} already sent, skipping", notificationId);
            return;
        }

        int attemptNo = notification.getAttemptCount() + 1;
        notification.setStatus(NotificationStatus.PROCESSING);
        notification.setAttemptCount(attemptNo);
        notificationRepository.save(notification);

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
            log.info("Notification {} sent", notificationId);
        } catch (Exception e) {
            notification.setStatus(NotificationStatus.FAILED);
            notificationRepository.save(notification);
            recordAttempt(notificationId, attemptNo, "FAILED", e.getMessage());
            log.warn("Notification {} failed: {}", notificationId, e.getMessage());
        }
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
