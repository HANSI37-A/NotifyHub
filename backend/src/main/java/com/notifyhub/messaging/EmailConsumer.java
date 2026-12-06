package com.notifyhub.messaging;

import com.notifyhub.config.RabbitConfig;
import com.notifyhub.delivery.DeliveryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("worker")
public class EmailConsumer {

    private static final Logger log = LoggerFactory.getLogger(EmailConsumer.class);

    private final DeliveryService deliveryService;

    public EmailConsumer(DeliveryService deliveryService) {
        this.deliveryService = deliveryService;
    }

    @RabbitListener(queues = RabbitConfig.EMAIL_QUEUE)
    public void handle(NotificationMessage message) {
        try {
            deliveryService.process(message.notificationId());
        } catch (Exception e) {
            // Never let an exception escape: the message would be rejected and could loop.
            log.error("Unexpected error while processing notification {}", message.notificationId(), e);
        }
    }
}
