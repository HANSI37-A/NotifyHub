package com.notifyhub.notification;

import java.time.Instant;
import java.util.List;

public record NotificationDetailResponse(NotificationResponse notification, List<AttemptResponse> attempts) {

    public record AttemptResponse(int attemptNo, String status, String errorMessage, Instant attemptedAt) {

        public static AttemptResponse from(DeliveryAttempt a) {
            return new AttemptResponse(a.getAttemptNo(), a.getStatus(), a.getErrorMessage(), a.getAttemptedAt());
        }
    }
}
