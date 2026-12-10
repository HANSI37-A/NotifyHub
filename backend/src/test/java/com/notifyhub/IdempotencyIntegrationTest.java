package com.notifyhub;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.notifyhub.common.BadRequestException;
import com.notifyhub.common.ConflictException;
import com.notifyhub.notification.CreateNotificationRequest;
import com.notifyhub.notification.NotificationService;
import com.notifyhub.notification.NotificationStatus;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class IdempotencyIntegrationTest extends IntegrationTestBase {

    @Test
    void sameKeyReturnsTheOriginalNotificationAndSendsOnlyOnce() {
        Fixture fixture = newTenantWithEmailTemplate();
        String recipient = uniqueEmail();
        String key = "booking-" + UUID.randomUUID();
        CreateNotificationRequest request = emailRequest(fixture, recipient);

        NotificationService.CreateResult first = notificationService.create(fixture.tenantId(), request, key);
        NotificationService.CreateResult second = notificationService.create(fixture.tenantId(), request, key);

        assertTrue(first.created());
        assertFalse(second.created());
        assertEquals(first.notification().getId(), second.notification().getId());

        awaitStatus(first.notification().getId(), NotificationStatus.SENT);
        assertEquals(1, mailsSentTo(recipient).size());
    }

    @Test
    void reusingAKeyForADifferentRequestIsRejected() {
        Fixture fixture = newTenantWithEmailTemplate();
        String key = "key-" + UUID.randomUUID();
        notificationService.create(fixture.tenantId(), emailRequest(fixture, uniqueEmail()), key);

        assertThrows(ConflictException.class, () ->
                notificationService.create(fixture.tenantId(), emailRequest(fixture, uniqueEmail()), key));
    }

    @Test
    void sameKeyInTwoTenantsCreatesTwoNotifications() {
        Fixture tenantA = newTenantWithEmailTemplate();
        Fixture tenantB = newTenantWithEmailTemplate();
        String key = "shared-" + UUID.randomUUID();

        NotificationService.CreateResult a = notificationService.create(tenantA.tenantId(),
                emailRequest(tenantA, uniqueEmail()), key);
        NotificationService.CreateResult b = notificationService.create(tenantB.tenantId(),
                emailRequest(tenantB, uniqueEmail()), key);

        assertTrue(a.created());
        assertTrue(b.created());
    }

    @Test
    void blankOrTooLongKeysAreRejected() {
        Fixture fixture = newTenantWithEmailTemplate();
        CreateNotificationRequest request = emailRequest(fixture, uniqueEmail());
        assertThrows(BadRequestException.class, () -> notificationService.create(fixture.tenantId(), request, "   "));
        assertThrows(BadRequestException.class,
                () -> notificationService.create(fixture.tenantId(), request, "x".repeat(101)));
    }

    @Test
    void concurrentRequestsWithTheSameKeyCreateExactlyOneNotification() throws Exception {
        Fixture fixture = newTenantWithEmailTemplate();
        String recipient = uniqueEmail();
        String key = "race-" + UUID.randomUUID();
        CreateNotificationRequest request = emailRequest(fixture, recipient);

        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<NotificationService.CreateResult>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                start.await();
                return notificationService.create(fixture.tenantId(), request, key);
            }));
        }
        start.countDown();

        Set<UUID> ids = new HashSet<>();
        int created = 0;
        for (Future<NotificationService.CreateResult> future : futures) {
            NotificationService.CreateResult result = future.get(30, TimeUnit.SECONDS);
            ids.add(result.notification().getId());
            if (result.created()) {
                created++;
            }
        }
        pool.shutdown();

        assertEquals(1, ids.size(), "every caller must get the same notification");
        assertEquals(1, created, "exactly one caller creates it");

        awaitStatus(ids.iterator().next(), NotificationStatus.SENT);
        assertEquals(1, mailsSentTo(recipient).size());
    }
}
