package com.tomatolive.payment;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.HexFormat;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Verifies "t=<unix seconds>,v1=<hex>" over "<t>.<raw body>". */
public final class WebhookSignatureVerifier {
    private static final long TOLERANCE_SECONDS = 300;
    private static final Pattern HEADER = Pattern.compile("t=(\\d{1,12}),v1=([0-9a-fA-F]{64})");

    private final SecretKeySpec key;
    private final Clock clock;

    public WebhookSignatureVerifier(String secret, Clock clock) {
        this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        this.clock = clock;
    }

    public boolean isValid(String header, byte[] rawBody) {
        if (header == null || rawBody == null) return false;
        var match = HEADER.matcher(header);
        if (!match.matches()) return false;
        long timestamp = Long.parseLong(match.group(1));
        if (Math.abs(clock.instant().getEpochSecond() - timestamp) > TOLERANCE_SECONDS) return false;
        return MessageDigest.isEqual(sign(match.group(1), rawBody), HexFormat.of().parseHex(match.group(2)));
    }

    byte[] sign(String timestamp, byte[] rawBody) {
        try {
            var mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            mac.update((timestamp + ".").getBytes(StandardCharsets.UTF_8));
            return mac.doFinal(rawBody);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 unavailable", e);
        }
    }
}
