package com.notifyhub.security;

import java.util.UUID;

/** The authenticated tenant for a request, taken from its API key. */
public record TenantPrincipal(UUID tenantId) {
}
