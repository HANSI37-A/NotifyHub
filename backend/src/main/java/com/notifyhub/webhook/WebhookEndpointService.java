package com.notifyhub.webhook;

import com.notifyhub.common.BadRequestException;
import java.net.URI;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class WebhookEndpointService {

    private final WebhookEndpointRepository repository;
    private final SsrfGuard ssrfGuard;
    private final SecureRandom random = new SecureRandom();

    public WebhookEndpointService(WebhookEndpointRepository repository, SsrfGuard ssrfGuard) {
        this.repository = repository;
        this.ssrfGuard = ssrfGuard;
    }

    /** Registers an endpoint and returns its signing secret, which is shown only this once. */
    public CreatedEndpoint create(UUID tenantId, String url) {
        URI uri;
        try {
            uri = ssrfGuard.parse(url);
            ssrfGuard.assertPublicHost(uri);
        } catch (UnsafeUrlException e) {
            throw new BadRequestException(e.getMessage());
        }
        byte[] secretBytes = new byte[32];
        random.nextBytes(secretBytes);
        String secret = "whsec_" + Base64.getUrlEncoder().withoutPadding().encodeToString(secretBytes);

        WebhookEndpoint endpoint = new WebhookEndpoint();
        endpoint.setTenantId(tenantId);
        endpoint.setUrl(uri.toString());
        endpoint.setSecret(secret);
        endpoint = repository.save(endpoint);
        return new CreatedEndpoint(endpoint.getId(), endpoint.getUrl(), secret, endpoint.isActive());
    }

    public List<WebhookEndpoint> list(UUID tenantId) {
        return repository.findByTenantIdOrderByIdAsc(tenantId);
    }

    public record CreatedEndpoint(UUID id, String url, String secret, boolean active) {
    }
}
