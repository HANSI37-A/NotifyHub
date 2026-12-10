package com.notifyhub;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.notifyhub.config.RetryProperties;
import com.notifyhub.messaging.RetryPolicy;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class RetryPolicyTest {

    private final RetryPolicy policy = new RetryPolicy(new RetryProperties(5,
            List.of(Duration.ofSeconds(10), Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15))));

    @Test
    void retriesUntilTheMaximumNumberOfAttempts() {
        assertTrue(policy.shouldRetry(1));
        assertTrue(policy.shouldRetry(4));
        assertFalse(policy.shouldRetry(5));
        assertFalse(policy.shouldRetry(6));
    }

    @Test
    void delayGrowsWithEachFailedAttempt() {
        assertEquals(Duration.ofSeconds(10), policy.delayAfter(1));
        assertEquals(Duration.ofMinutes(1), policy.delayAfter(2));
        assertEquals(Duration.ofMinutes(5), policy.delayAfter(3));
        assertEquals(Duration.ofMinutes(15), policy.delayAfter(4));
    }

    @Test
    void lastDelayRepeatsBeyondTheList() {
        assertEquals(Duration.ofMinutes(15), policy.delayAfter(9));
    }

    @Test
    void maxDelayIsTheLongestConfiguredDelay() {
        assertEquals(Duration.ofMinutes(15), policy.maxDelay());
    }

    @Test
    void rejectsConfigurationWithTooFewDelays() {
        assertThrows(IllegalArgumentException.class,
                () -> new RetryPolicy(new RetryProperties(5, List.of(Duration.ofSeconds(10)))));
    }

    @Test
    void rejectsZeroAttempts() {
        assertThrows(IllegalArgumentException.class,
                () -> new RetryPolicy(new RetryProperties(0, List.of())));
    }

    @Test
    void singleAttemptNeverRetries() {
        RetryPolicy once = new RetryPolicy(new RetryProperties(1, List.of()));
        assertFalse(once.shouldRetry(1));
    }
}
