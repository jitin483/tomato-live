package com.tomatolive.payment;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;

class WebhookSignatureVerifierTest {
    private final long now = 1_800_000_000L;
    private final byte[] body = "{\"id\":\"evt_1\"}".getBytes();
    private final WebhookSignatureVerifier verifier = new WebhookSignatureVerifier(
            "whsec_aiopen_r2_test", Clock.fixed(Instant.ofEpochSecond(now), ZoneOffset.UTC));

    private String header(long t) {
        return "t=" + t + ",v1=" + HexFormat.of().formatHex(verifier.sign(Long.toString(t), body));
    }
    @Test void matchesIndependentlyComputedVector() throws Exception {
        var mac = javax.crypto.Mac.getInstance("HmacSHA256");
        mac.init(new javax.crypto.spec.SecretKeySpec("whsec_aiopen_r2_test".getBytes(), "HmacSHA256"));
        var expected = mac.doFinal((now + ".{\"id\":\"evt_1\"}").getBytes());
        assertTrue(verifier.isValid("t=" + now + ",v1=" + HexFormat.of().formatHex(expected), body));
    }
    @Test void acceptsValidSignatureAtToleranceEdge() {
        assertTrue(verifier.isValid(header(now), body));
        assertTrue(verifier.isValid(header(now - 300), body));
    }
    @Test void rejectsStaleAndFutureTimestamps() {
        assertFalse(verifier.isValid(header(now - 301), body));
        assertFalse(verifier.isValid(header(now + 301), body));
    }
    @Test void rejectsTamperingAndMalformedHeaders() {
        assertFalse(verifier.isValid(header(now), "{\"id\":\"evt_2\"}".getBytes()));
        assertFalse(verifier.isValid("t=" + now + ",v1=abc", body));
        assertFalse(verifier.isValid(null, body));
    }
}
