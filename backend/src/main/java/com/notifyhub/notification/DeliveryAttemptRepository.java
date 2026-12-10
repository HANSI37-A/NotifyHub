package com.notifyhub.notification;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeliveryAttemptRepository extends JpaRepository<DeliveryAttempt, UUID> {

    /** Ordered by time, because a replay restarts attempt numbering at 1. */
    List<DeliveryAttempt> findByNotificationIdOrderByAttemptedAtAsc(UUID notificationId);
}
