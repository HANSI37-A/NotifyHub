package com.notifyhub.notification;

public enum Channel {
    EMAIL,
    WEBHOOK,
    SMS;

    /** Used as the RabbitMQ routing key. */
    public String routingKey() {
        return name().toLowerCase();
    }

    /** SMS is a stretch goal and not implemented yet. */
    public boolean isSupported() {
        return this == EMAIL || this == WEBHOOK;
    }
}
