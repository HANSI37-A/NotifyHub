package com.notifyhub.messaging;

import com.notifyhub.config.RabbitConfig;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class NotificationPublisher {

    private static final Logger log = LoggerFactory.getLogger(NotificationPublisher.class);

    private final RabbitTemplate rabbitTemplate;

    public NotificationPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    /** Runs only after the database transaction has committed. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onNotificationCreated(NotificationCreatedEvent event) {
        NotificationMessage message = event.message();
        try {
            publish(message);
        } catch (Exception e) {
            // The row stays QUEUED and the sweeper republishes it later.
            log.error("Could not publish notification {} to RabbitMQ; the sweeper will retry",
                    message.notificationId(), e);
        }
    }

    /** Puts a message on the main exchange. Throws if RabbitMQ is unavailable. */
    public void publish(NotificationMessage message) {
        rabbitTemplate.convertAndSend(RabbitConfig.EXCHANGE, message.channel(), message);
    }

    /** Parks the message in the retry queue for this delay; it returns to the channel queue afterwards. */
    public void publishRetry(NotificationMessage message, Duration delay) {
        rabbitTemplate.convertAndSend(RabbitConfig.retryName(delay), message.channel(), message);
    }

    /** Retries are exhausted: keep the message in the dead-letter queue for inspection. */
    public void publishDeadLetter(NotificationMessage message) {
        rabbitTemplate.convertAndSend(RabbitConfig.DLX, RabbitConfig.DEAD_ROUTING_KEY, message);
    }
}
