package com.notifyhub.webhook;

import com.notifyhub.config.WebhookProperties;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import org.springframework.stereotype.Component;

/**
 * Stops webhooks from being used to attack internal systems (SSRF). A tenant must never be able
 * to make NotifyHub call localhost, a private network, or a cloud metadata address.
 *
 * Known limitation: the check resolves DNS right before sending, but the HTTP client resolves
 * again when it connects, so a DNS-rebinding attack is still theoretically possible. Production
 * systems pin the resolved address or send through an egress proxy.
 */
@Component
public class SsrfGuard {

    private final WebhookProperties properties;

    public SsrfGuard(WebhookProperties properties) {
        this.properties = properties;
    }

    /** Checks the shape of the URL (scheme, host, no credentials). */
    public URI parse(String url) {
        if (url == null || url.isBlank()) {
            throw new UnsafeUrlException("URL is required");
        }
        URI uri;
        try {
            uri = new URI(url.trim());
        } catch (URISyntaxException e) {
            throw new UnsafeUrlException("URL is not valid");
        }
        String scheme = uri.getScheme();
        if (scheme == null) {
            throw new UnsafeUrlException("URL must start with https://");
        }
        boolean https = scheme.equalsIgnoreCase("https");
        boolean http = scheme.equalsIgnoreCase("http");
        if (!https && !(http && properties.allowInsecure())) {
            throw new UnsafeUrlException("Only https URLs are allowed");
        }
        if (uri.getHost() == null || uri.getHost().isBlank()) {
            throw new UnsafeUrlException("URL must contain a host name");
        }
        if (uri.getUserInfo() != null) {
            throw new UnsafeUrlException("URLs with embedded credentials are not allowed");
        }
        return uri;
    }

    /** Resolves the host and rejects private, loopback and other internal addresses. */
    public void assertPublicHost(URI uri) {
        if (properties.allowPrivateAddresses()) {
            return;
        }
        InetAddress[] addresses;
        try {
            addresses = InetAddress.getAllByName(uri.getHost());
        } catch (UnknownHostException e) {
            throw new UnsafeUrlException("Host name cannot be resolved");
        }
        for (InetAddress address : addresses) {
            if (isBlocked(address)) {
                throw new UnsafeUrlException("URL points to a private or internal address");
            }
        }
    }

    public static boolean isBlocked(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return true;
        }
        byte[] bytes = address.getAddress();
        if (bytes.length == 4) {
            int first = bytes[0] & 0xFF;
            int second = bytes[1] & 0xFF;
            int third = bytes[2] & 0xFF;
            if (first == 0) {
                return true;                                         // 0.0.0.0/8
            }
            if (first == 100 && second >= 64 && second <= 127) {
                return true;                                         // 100.64.0.0/10 carrier-grade NAT
            }
            if (first == 192 && second == 0 && third == 0) {
                return true;                                         // 192.0.0.0/24
            }
            if (first == 198 && (second == 18 || second == 19)) {
                return true;                                         // 198.18.0.0/15 benchmarking
            }
            return first >= 240;                                     // reserved
        }
        if (bytes.length == 16) {
            return (bytes[0] & 0xFE) == 0xFC;                        // fc00::/7 unique local
        }
        return false;
    }
}
