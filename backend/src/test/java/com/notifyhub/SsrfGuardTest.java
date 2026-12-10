package com.notifyhub;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.notifyhub.config.WebhookProperties;
import com.notifyhub.webhook.SsrfGuard;
import com.notifyhub.webhook.UnsafeUrlException;
import java.net.InetAddress;
import java.net.URI;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class SsrfGuardTest {

    private final SsrfGuard strict = new SsrfGuard(new WebhookProperties(Duration.ofSeconds(5), false, false));

    @Test
    void acceptsAnHttpsUrl() {
        URI uri = strict.parse("https://example.com/hooks/notifyhub");
        assertEquals("example.com", uri.getHost());
    }

    @Test
    void rejectsPlainHttpUnlessAllowed() {
        assertThrows(UnsafeUrlException.class, () -> strict.parse("http://example.com/hook"));
        SsrfGuard dev = new SsrfGuard(new WebhookProperties(Duration.ofSeconds(5), true, false));
        assertDoesNotThrow(() -> dev.parse("http://example.com/hook"));
    }

    @Test
    void rejectsMalformedAndDangerousUrls() {
        assertThrows(UnsafeUrlException.class, () -> strict.parse(null));
        assertThrows(UnsafeUrlException.class, () -> strict.parse("   "));
        assertThrows(UnsafeUrlException.class, () -> strict.parse("not a url"));
        assertThrows(UnsafeUrlException.class, () -> strict.parse("ftp://example.com/file"));
        assertThrows(UnsafeUrlException.class, () -> strict.parse("file:///etc/passwd"));
        assertThrows(UnsafeUrlException.class, () -> strict.parse("https://user:secret@example.com/hook"));
    }

    @Test
    void blocksInternalAddresses() {
        String[] blocked = {
                "https://127.0.0.1/x",
                "https://10.1.2.3/x",
                "https://172.16.0.9/x",
                "https://192.168.0.5/x",
                "https://169.254.169.254/latest/meta-data",
                "https://100.64.0.1/x",
                "https://0.0.0.0/x",
                "https://[::1]/x",
                "https://[fd00::1]/x"
        };
        for (String url : blocked) {
            URI uri = strict.parse(url);
            assertThrows(UnsafeUrlException.class, () -> strict.assertPublicHost(uri), url);
        }
    }

    @Test
    void allowsAPublicAddress() {
        URI uri = strict.parse("https://8.8.8.8/hook");
        assertDoesNotThrow(() -> strict.assertPublicHost(uri));
    }

    @Test
    void privateAddressesAreAllowedOnlyWhenExplicitlyEnabled() {
        SsrfGuard dev = new SsrfGuard(new WebhookProperties(Duration.ofSeconds(5), true, true));
        URI uri = dev.parse("http://127.0.0.1:8080/hook");
        assertDoesNotThrow(() -> dev.assertPublicHost(uri));
    }

    @Test
    void isBlockedClassifiesAddresses() throws Exception {
        assertTrue(SsrfGuard.isBlocked(InetAddress.getByName("192.168.1.1")));
        assertTrue(SsrfGuard.isBlocked(InetAddress.getByName("224.0.0.1")));
        assertFalse(SsrfGuard.isBlocked(InetAddress.getByName("8.8.8.8")));
        assertFalse(SsrfGuard.isBlocked(InetAddress.getByName("1.1.1.1")));
    }
}
