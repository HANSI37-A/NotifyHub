package com.notifyhub.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "notifyhub")
public record NotifyHubProperties(String apiKeyPepper, String adminToken, String mailFrom) {
}
