package com.notifyhub.messaging;

import com.notifyhub.config.RabbitConfig;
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
            rabbitTemplate.convertAndSend(RabbitConfig.EXCHANGE, message.channel(), message);
        } catch (Exception e) {
            // The row stays QUEUED. In week 2 a sweeper job republishes stuck notifications.
            log.error("Could not publish notification {} to RabbitMQ", message.notificationId(), e);
        }
    }
}
