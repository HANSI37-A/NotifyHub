package com.notifyhub.tenant;

import com.notifyhub.config.NotifyHubProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import org.springframework.stereotype.Component;

/**
 * Creates API keys and hashes them. Only the hash is stored in the database, so a database
 * leak does not reveal usable keys. The pepper is a secret from the environment that is mixed
 * into every hash.
 */
@Component
public class ApiKeyHasher {

    public static final String KEY_PREFIX = "nh_live_";
    private static final int LOOKUP_PREFIX_LENGTH = 8;

    private final SecureRandom random = new SecureRandom();
    private final String pepper;

    public ApiKeyHasher(NotifyHubProperties properties) {
        this.pepper = properties.apiKeyPepper();
    }

    public GeneratedKey generate() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String secret = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String fullKey = KEY_PREFIX + secret;
        return new GeneratedKey(fullKey, prefixOf(fullKey), hash(fullKey));
    }

    /** The short, non-secret part used to find the key row quickly. Null if the key looks invalid. */
    public String prefixOf(String fullKey) {
        if (fullKey == null || !fullKey.startsWith(KEY_PREFIX)
                || fullKey.length() < KEY_PREFIX.length() + LOOKUP_PREFIX_LENGTH) {
            return null;
        }
        return fullKey.substring(KEY_PREFIX.length(), KEY_PREFIX.length() + LOOKUP_PREFIX_LENGTH);
    }

    public String hash(String fullKey) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest((pepper + fullKey).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    /** Constant-time comparison, so response timing leaks nothing about the stored hash. */
    public boolean matches(String fullKey, String storedHash) {
        return MessageDigest.isEqual(
                hash(fullKey).getBytes(StandardCharsets.UTF_8),
                storedHash.getBytes(StandardCharsets.UTF_8));
    }

    public record GeneratedKey(String fullKey, String prefix, String hash) {
    }
}
