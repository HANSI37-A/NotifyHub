package com.notifyhub;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.notifyhub.webhook.HmacSigner;
import org.junit.jupiter.api.Test;

class HmacSignerTest {

    private final HmacSigner signer = new HmacSigner();
    private static final String SECRET = "whsec_test_secret";
    private static final String BODY = "{\"hello\":\"world\"}";

    @Test
    void signatureIsDeterministic() {
        assertEquals(signer.sign(SECRET, 1000L, BODY), signer.sign(SECRET, 1000L, BODY));
        assertEquals(64, signer.sign(SECRET, 1000L, BODY).length());
    }

    @Test
    void validHeaderVerifies() {
        String header = signer.header(SECRET, 1000L, BODY);
        assertTrue(header.startsWith("t=1000,v1="));
        assertTrue(signer.verify(SECRET, header, BODY, 300, 1100L));
    }

    @Test
    void modifiedBodyIsRejected() {
        String header = signer.header(SECRET, 1000L, BODY);
        assertFalse(signer.verify(SECRET, header, BODY + " ", 300, 1100L));
    }

    @Test
    void wrongSecretIsRejected() {
        String header = signer.header(SECRET, 1000L, BODY);
        assertFalse(signer.verify("whsec_other", header, BODY, 300, 1100L));
    }

    @Test
    void oldTimestampIsRejectedToStopReplays() {
        String header = signer.header(SECRET, 1000L, BODY);
        assertFalse(signer.verify(SECRET, header, BODY, 300, 1000L + 301));
    }

    @Test
    void differentTimestampsGiveDifferentSignatures() {
        assertNotEquals(signer.sign(SECRET, 1000L, BODY), signer.sign(SECRET, 1001L, BODY));
    }

    @Test
    void malformedHeadersAreRejected() {
        assertFalse(signer.verify(SECRET, null, BODY, 300, 1000L));
        assertFalse(signer.verify(SECRET, "garbage", BODY, 300, 1000L));
        assertFalse(signer.verify(SECRET, "t=abc,v1=123", BODY, 300, 1000L));
        assertFalse(signer.verify(SECRET, "t=1000", BODY, 300, 1000L));
    }
}
