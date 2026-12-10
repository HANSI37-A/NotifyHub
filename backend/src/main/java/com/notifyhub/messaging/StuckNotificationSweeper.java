package com.notifyhub.messaging;

import com.notifyhub.config.SweeperProperties;
import com.notifyhub.notification.Notification;
import com.notifyhub.notification.NotificationRepository;
import com.notifyhub.notification.NotificationStatus;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Saving to PostgreSQL and publishing to RabbitMQ are not one atomic step. If the app crashes or
 * RabbitMQ is down in between, a notification can sit in QUEUED (or RETRYING) forever. This job
 * finds such rows and republishes them.
 */
@Component
@Profile("worker")
public class StuckNotificationSweeper {

    private static final Logger log = LoggerFactory.getLogger(StuckNotificationSweeper.class);

    private final NotificationRepository notificationRepository;
    private final NotificationPublisher publisher;
    private final SweeperProperties properties;
    private final RetryPolicy retryPolicy;
    private final TransactionTemplate transactionTemplate;

    public StuckNotificationSweeper(NotificationRepository notificationRepository,
                                    NotificationPublisher publisher,
                                    SweeperProperties properties,
                                    RetryPolicy retryPolicy,
                                    PlatformTransactionManager transactionManager) {
        this.notificationRepository = notificationRepository;
        this.publisher = publisher;
        this.properties = properties;
        this.retryPolicy = retryPolicy;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Scheduled(fixedDelayString = "${notifyhub.sweeper.interval-ms}")
    public void scheduledSweep() {
        try {
            int republished = sweepOnce();
            if (republished > 0) {
                log.info("Sweeper republished {} stuck notifications", republished);
            }
        } catch (Exception e) {
            log.error("Sweeper run failed", e);
        }
    }

    /** One pass. Returns how many notifications were republished. */
    public int sweepOnce() {
        Instant now = Instant.now();
        Instant queuedCutoff = now.minusSeconds(properties.stuckAfterSeconds());
        // A RETRYING notification legitimately waits in a retry queue, so give it the longest delay extra.
        Instant retryingCutoff = queuedCutoff.minus(retryPolicy.maxDelay());

        Integer count = transactionTemplate.execute(status ->
                republish(NotificationStatus.QUEUED, queuedCutoff)
                        + republish(NotificationStatus.RETRYING, retryingCutoff));
        return count == null ? 0 : count;
    }

    private int republish(NotificationStatus status, Instant cutoff) {
        List<Notification> stale = notificationRepository.lockStale(status.name(), cutoff, properties.batchSize());
        int republished = 0;
        for (Notification notification : stale) {
            try {
                publisher.publish(new NotificationMessage(notification.getId(), notification.getTenantId(),
                        notification.getChannel().routingKey(), notification.getAttemptCount() + 1));
                notification.setStatus(NotificationStatus.QUEUED);
                // Touch the row so the next sweep does not pick it up again straight away.
                notification.setUpdatedAt(Instant.now());
                republished++;
            } catch (Exception e) {
                log.warn("Could not republish notification {}: {}", notification.getId(), e.getMessage());
            }
        }
        return republished;
    }
}
