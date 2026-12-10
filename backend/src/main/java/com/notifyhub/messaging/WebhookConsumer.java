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
public class WebhookConsumer {

    private static final Logger log = LoggerFactory.getLogger(WebhookConsumer.class);

    private final DeliveryService deliveryService;

    public WebhookConsumer(DeliveryService deliveryService) {
        this.deliveryService = deliveryService;
    }

    @RabbitListener(queues = RabbitConfig.WEBHOOK_QUEUE)
    public void handle(NotificationMessage message) {
        try {
            deliveryService.process(message.notificationId());
        } catch (Exception e) {
            log.error("Unexpected error while processing notification {}", message.notificationId(), e);
        }
    }
}
