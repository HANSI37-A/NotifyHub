package com.notifyhub.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Attempt 1 is immediate. After a failed attempt n, the notification waits delays[n-1]
 * before the next attempt, so delays needs (maxAttempts - 1) entries.
 */
@ConfigurationProperties(prefix = "notifyhub.retry")
public record RetryProperties(int maxAttempts, List<Duration> delays) {
}
