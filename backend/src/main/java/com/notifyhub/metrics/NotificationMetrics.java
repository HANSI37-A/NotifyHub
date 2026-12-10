package com.notifyhub.metrics;

import com.notifyhub.notification.Channel;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import org.springframework.stereotype.Component;

/**
 * Custom business metrics. Prometheus exposes them as notifications_created_total,
 * notifications_delivered_total, notifications_retried_total, notifications_dead_lettered_total
 * and notifications_delivery_duration_seconds.
 */
@Component
public class NotificationMetrics {

    private final MeterRegistry registry;

    public NotificationMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    public void created(Channel channel) {
        counter("notifications.created", channel).increment();
    }

    public void delivered(Channel channel, boolean success, Duration duration) {
        String result = success ? "success" : "failure";
        Counter.builder("notifications.delivered")
                .tag("channel", channel.routingKey())
                .tag("result", result)
                .register(registry)
                .increment();
        Timer.builder("notifications.delivery.duration")
                .tag("channel", channel.routingKey())
                .tag("result", result)
                .register(registry)
                .record(duration);
    }

    public void retried(Channel channel) {
        counter("notifications.retried", channel).increment();
    }

    public void deadLettered(Channel channel) {
        counter("notifications.dead_lettered", channel).increment();
    }

    private Counter counter(String name, Channel channel) {
        return Counter.builder(name).tag("channel", channel.routingKey()).register(registry);
    }
}
