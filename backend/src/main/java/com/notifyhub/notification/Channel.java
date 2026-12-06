package com.notifyhub.notification;

public enum Channel {
    EMAIL,
    WEBHOOK,
    SMS;

    /** Used as the RabbitMQ routing key. */
    public String routingKey() {
        return name().toLowerCase();
    }
}
