package com.notifyhub.notification;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationRepository
        extends JpaRepository<Notification, UUID>, JpaSpecificationExecutor<Notification> {

    Optional<Notification> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<Notification> findByTenantIdAndIdempotencyKey(UUID tenantId, String idempotencyKey);

    /**
     * Locks stale rows for the sweeper. SKIP LOCKED means two workers never pick the same rows.
     * Must run inside a transaction.
     */
    @Query(value = """
            SELECT * FROM notifications
            WHERE status = :status AND updated_at < :cutoff
            ORDER BY updated_at
            LIMIT :limit
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<Notification> lockStale(@Param("status") String status,
                                 @Param("cutoff") Instant cutoff,
                                 @Param("limit") int limit);
}
