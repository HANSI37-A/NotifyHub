package com.notifyhub.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "notifyhub.rate-limit")
public record RateLimitProperties(boolean enabled, int capacity, double refillPerSecond) {
}
