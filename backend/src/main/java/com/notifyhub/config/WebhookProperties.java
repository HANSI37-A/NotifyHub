package com.notifyhub.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * allowInsecure and allowPrivateAddresses exist only for local development and tests.
 * Keep both false in production.
 */
@ConfigurationProperties(prefix = "notifyhub.webhook")
public record WebhookProperties(Duration timeout, boolean allowInsecure, boolean allowPrivateAddresses) {
}
