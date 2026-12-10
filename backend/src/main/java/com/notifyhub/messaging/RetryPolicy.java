package com.notifyhub.messaging;

import com.notifyhub.config.RetryProperties;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;

/** Pure decision logic: should a failed attempt be retried, and after how long? */
@Component
public class RetryPolicy {

    private final int maxAttempts;
    private final List<Duration> delays;

    public RetryPolicy(RetryProperties properties) {
        if (properties.maxAttempts() < 1) {
            throw new IllegalArgumentException("notifyhub.retry.max-attempts must be at least 1");
        }
        List<Duration> configured = properties.delays() == null ? List.of() : properties.delays();
        if (properties.maxAttempts() > 1 && configured.size() < properties.maxAttempts() - 1) {
            throw new IllegalArgumentException(
                    "notifyhub.retry.delays needs at least max-attempts - 1 entries");
        }
        this.maxAttempts = properties.maxAttempts();
        this.delays = List.copyOf(configured);
    }

    public int maxAttempts() {
        return maxAttempts;
    }

    /** attemptNo is the attempt that just failed (1 for the first try). */
    public boolean shouldRetry(int attemptNo) {
        return attemptNo < maxAttempts;
    }

    /** How long to wait after the given failed attempt. Beyond the list, the last delay repeats. */
    public Duration delayAfter(int attemptNo) {
        int index = Math.min(Math.max(attemptNo - 1, 0), delays.size() - 1);
        return delays.get(index);
    }

    public Duration maxDelay() {
        return delays.stream().max(Comparator.naturalOrder()).orElse(Duration.ZERO);
    }

    public List<Duration> delays() {
        return delays;
    }
}
