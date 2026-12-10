package com.notifyhub.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "notifyhub.sweeper")
public record SweeperProperties(long intervalMs, long stuckAfterSeconds, int batchSize) {
}
