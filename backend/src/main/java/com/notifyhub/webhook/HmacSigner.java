package com.notifyhub.webhook;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * Signs webhook bodies so receivers can prove a request really came from NotifyHub.
 * Header format:  X-NotifyHub-Signature: t=<unix seconds>,v1=<hex HMAC-SHA256(secret, t + "." + body)>
 */
@Component
public class HmacSigner {

    public String sign(String secret, long timestamp, String body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] signature = mac.doFinal((timestamp + "." + body).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(signature);
        } catch (Exception e) {
            throw new IllegalStateException("Could not compute HMAC signature", e);
        }
    }

    public String header(String secret, long timestamp, String body) {
        return "t=" + timestamp + ",v1=" + sign(secret, timestamp, body);
    }

    /**
     * What a webhook receiver should do. Returns false for a wrong signature, a modified body,
     * a malformed header, or a timestamp outside the tolerance (replay protection).
     */
    public boolean verify(String secret, String header, String body, long toleranceSeconds, long nowEpochSeconds) {
        if (header == null || body == null) {
            return false;
        }
        Long timestamp = null;
        String signature = null;
        for (String part : header.split(",")) {
            String[] keyValue = part.trim().split("=", 2);
            if (keyValue.length != 2) {
                continue;
            }
            if (keyValue[0].equals("t")) {
                try {
                    timestamp = Long.parseLong(keyValue[1]);
                } catch (NumberFormatException e) {
                    return false;
                }
            } else if (keyValue[0].equals("v1")) {
                signature = keyValue[1];
            }
        }
        if (timestamp == null || signature == null) {
            return false;
        }
        if (Math.abs(nowEpochSeconds - timestamp) > toleranceSeconds) {
            return false;
        }
        String expected = sign(secret, timestamp, body);
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                signature.getBytes(StandardCharsets.UTF_8));
    }
}
