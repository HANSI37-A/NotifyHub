package com.notifyhub.delivery;

import com.notifyhub.notification.Channel;
import com.notifyhub.notification.Notification;

/** One implementation per channel (strategy pattern). Add WebhookSender and SmsSender later. */
public interface ChannelSender {

    Channel channel();

    /** Sends the message or throws DeliveryException. */
    void send(Notification notification, RenderedMessage message);
}
