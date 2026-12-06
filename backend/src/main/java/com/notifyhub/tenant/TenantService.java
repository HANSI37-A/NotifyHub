package com.notifyhub.tenant;

import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TenantService {

    private final TenantRepository tenantRepository;
    private final ApiKeyRepository apiKeyRepository;
    private final ApiKeyHasher hasher;

    public TenantService(TenantRepository tenantRepository, ApiKeyRepository apiKeyRepository,
                         ApiKeyHasher hasher) {
        this.tenantRepository = tenantRepository;
        this.apiKeyRepository = apiKeyRepository;
        this.hasher = hasher;
    }

    /** Creates a tenant and its first API key. The full key is returned once and never stored. */
    @Transactional
    public CreatedTenant createTenant(String name) {
        Tenant tenant = new Tenant();
        tenant.setName(name);
        tenant = tenantRepository.save(tenant);

        ApiKeyHasher.GeneratedKey generated = hasher.generate();
        ApiKey apiKey = new ApiKey();
        apiKey.setTenantId(tenant.getId());
        apiKey.setKeyPrefix(generated.prefix());
        apiKey.setKeyHash(generated.hash());
        apiKey.setLabel("default");
        apiKeyRepository.save(apiKey);

        return new CreatedTenant(tenant.getId(), tenant.getName(), generated.fullKey());
    }

    /** Returns the tenant id if the API key is valid and not revoked. */
    @Transactional(readOnly = true)
    public Optional<UUID> authenticate(String fullKey) {
        String prefix = hasher.prefixOf(fullKey);
        if (prefix == null) {
            return Optional.empty();
        }
        return apiKeyRepository.findByKeyPrefixAndRevokedAtIsNull(prefix)
                .filter(key -> hasher.matches(fullKey, key.getKeyHash()))
                .map(ApiKey::getTenantId);
    }

    public record CreatedTenant(UUID tenantId, String name, String apiKey) {
    }
}
