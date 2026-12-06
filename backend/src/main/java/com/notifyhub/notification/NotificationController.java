package com.notifyhub.notification;

import com.notifyhub.common.PageResponse;
import com.notifyhub.security.TenantPrincipal;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("api")
@RequestMapping("/v1/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    /** Returns 202 Accepted: the notification is queued, delivery happens in the background. */
    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public NotificationResponse create(@AuthenticationPrincipal TenantPrincipal tenant,
                                       @Valid @RequestBody CreateNotificationRequest request) {
        return NotificationResponse.from(notificationService.create(tenant.tenantId(), request));
    }

    @GetMapping("/{id}")
    public NotificationDetailResponse get(@AuthenticationPrincipal TenantPrincipal tenant,
                                          @PathVariable UUID id) {
        return notificationService.getDetail(tenant.tenantId(), id);
    }

    @GetMapping
    public PageResponse<NotificationResponse> list(
            @AuthenticationPrincipal TenantPrincipal tenant,
            @RequestParam(required = false) NotificationStatus status,
            @RequestParam(required = false) Channel channel,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                notificationService.list(tenant.tenantId(), status, channel, page, size),
                NotificationResponse::from);
    }
}
