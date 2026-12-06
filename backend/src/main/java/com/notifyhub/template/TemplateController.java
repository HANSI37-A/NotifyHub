package com.notifyhub.template;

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
@RequestMapping("/v1/templates")
public class TemplateController {

    private final TemplateService templateService;

    public TemplateController(TemplateService templateService) {
        this.templateService = templateService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TemplateResponse create(@AuthenticationPrincipal TenantPrincipal tenant,
                                   @Valid @RequestBody CreateTemplateRequest request) {
        return TemplateResponse.from(templateService.create(tenant.tenantId(), request));
    }

    @GetMapping
    public List<TemplateResponse> list(@AuthenticationPrincipal TenantPrincipal tenant) {
        return templateService.list(tenant.tenantId()).stream().map(TemplateResponse::from).toList();
    }
}
