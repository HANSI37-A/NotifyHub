package com.notifyhub.webhook;

import com.notifyhub.security.TenantPrincipal;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("api")
@RequestMapping("/v1/webhook-endpoints")
public class WebhookEndpointController {

    private final WebhookEndpointService service;

    public WebhookEndpointController(WebhookEndpointService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WebhookEndpointService.CreatedEndpoint create(@AuthenticationPrincipal TenantPrincipal tenant,
                                                         @Valid @RequestBody CreateWebhookEndpointRequest request) {
        return service.create(tenant.tenantId(), request.url());
    }

    @GetMapping
    public List<WebhookEndpointResponse> list(@AuthenticationPrincipal TenantPrincipal tenant) {
        return service.list(tenant.tenantId()).stream().map(WebhookEndpointResponse::from).toList();
    }
}
