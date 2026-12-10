package com.notifyhub;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.notifyhub.ratelimit.RedisTokenBucket;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class RedisTokenBucketIntegrationTest extends IntegrationTestBase {

    @Autowired RedisTokenBucket bucket;

    @Test
    void allowsUpToCapacityThenRejectsWithARetryHint() {
        String key = "test:" + UUID.randomUUID();
        for (int i = 0; i < 3; i++) {
            assertTrue(bucket.tryConsume(key, 3, 0.01).allowed(), "request " + (i + 1) + " should pass");
        }
        RedisTokenBucket.Result rejected = bucket.tryConsume(key, 3, 0.01);
        assertFalse(rejected.allowed());
        assertTrue(rejected.retryAfterMillis() > 0);
    }

    @Test
    void bucketsAreIndependentPerKey() {
        String keyA = "test:" + UUID.randomUUID();
        String keyB = "test:" + UUID.randomUUID();
        assertTrue(bucket.tryConsume(keyA, 1, 0.01).allowed());
        assertFalse(bucket.tryConsume(keyA, 1, 0.01).allowed());
        assertTrue(bucket.tryConsume(keyB, 1, 0.01).allowed());
    }

    @Test
    void tokensRefillOverTime() throws InterruptedException {
        String key = "test:" + UUID.randomUUID();
        assertTrue(bucket.tryConsume(key, 1, 5).allowed());
        assertFalse(bucket.tryConsume(key, 1, 5).allowed());
        Thread.sleep(450);   // 5 tokens per second means one token every 200ms
        assertTrue(bucket.tryConsume(key, 1, 5).allowed());
    }
}
