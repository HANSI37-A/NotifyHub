package com.notifyhub;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.notifyhub.config.NotifyHubProperties;
import com.notifyhub.tenant.ApiKeyHasher;
import org.junit.jupiter.api.Test;

class ApiKeyHasherTest {

    private final ApiKeyHasher hasher =
            new ApiKeyHasher(new NotifyHubProperties("test-pepper", "admin", "from@test.local"));

    @Test
    void generatedKeyHasExpectedShape() {
        ApiKeyHasher.GeneratedKey key = hasher.generate();
        assertTrue(key.fullKey().startsWith("nh_live_"));
        assertEquals(8, key.prefix().length());
        assertEquals(key.prefix(), hasher.prefixOf(key.fullKey()));
        assertEquals(64, key.hash().length());
    }

    @Test
    void correctKeyMatchesAndWrongKeyDoesNot() {
        ApiKeyHasher.GeneratedKey key = hasher.generate();
        assertTrue(hasher.matches(key.fullKey(), key.hash()));
        assertFalse(hasher.matches(key.fullKey() + "x", key.hash()));
    }

    @Test
    void twoGeneratedKeysAreDifferent() {
        assertNotEquals(hasher.generate().fullKey(), hasher.generate().fullKey());
    }

    @Test
    void differentPepperGivesDifferentHash() {
        ApiKeyHasher other = new ApiKeyHasher(new NotifyHubProperties("other-pepper", "admin", "from@test.local"));
        ApiKeyHasher.GeneratedKey key = hasher.generate();
        assertNotEquals(key.hash(), other.hash(key.fullKey()));
    }

    @Test
    void malformedKeysHaveNoPrefix() {
        assertNull(hasher.prefixOf(null));
        assertNull(hasher.prefixOf("not-a-key"));
        assertNull(hasher.prefixOf("nh_live_abc"));
    }
}
