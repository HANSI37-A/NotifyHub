package com.notifyhub;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.notifyhub.metrics.NotificationMetrics;
import com.notifyhub.notification.Channel;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class NotificationMetricsTest {

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final NotificationMetrics metrics = new NotificationMetrics(registry);

    @Test
    void countsCreatedNotificationsPerChannel() {
        metrics.created(Channel.EMAIL);
        metrics.created(Channel.EMAIL);
        metrics.created(Channel.WEBHOOK);
        assertEquals(2.0, registry.get("notifications.created").tag("channel", "email").counter().count());
        assertEquals(1.0, registry.get("notifications.created").tag("channel", "webhook").counter().count());
    }

    @Test
    void recordsDeliveriesWithResultAndDuration() {
        metrics.delivered(Channel.EMAIL, true, Duration.ofMillis(120));
        metrics.delivered(Channel.EMAIL, false, Duration.ofMillis(30));
        assertEquals(1.0, registry.get("notifications.delivered")
                .tag("channel", "email").tag("result", "success").counter().count());
        assertEquals(1.0, registry.get("notifications.delivered")
                .tag("channel", "email").tag("result", "failure").counter().count());
        assertEquals(1L, registry.get("notifications.delivery.duration")
                .tag("channel", "email").tag("result", "success").timer().count());
    }

    @Test
    void countsRetriesAndDeadLetters() {
        metrics.retried(Channel.EMAIL);
        metrics.deadLettered(Channel.EMAIL);
        assertEquals(1.0, registry.get("notifications.retried").tag("channel", "email").counter().count());
        assertEquals(1.0, registry.get("notifications.dead_lettered").tag("channel", "email").counter().count());
    }
}
