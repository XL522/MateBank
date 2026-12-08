package com.matebank.service;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

final class MemeDownloadRef {
    static final Duration LIFETIME = Duration.ofMinutes(15);
    private static final Pattern FORMAT = Pattern.compile("[A-Za-z0-9_-]{1,2800}\\.[A-Za-z0-9_-]{43}");
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DECODER = Base64.getUrlDecoder();
    private static final String ALGORITHM = "HmacSHA256";

    private final SecretKeySpec key;
    private final Clock clock;

    MemeDownloadRef(Clock clock) {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        this.key = new SecretKeySpec(bytes, ALGORITHM);
        this.clock = clock;
    }

    String sign(URI uri) {
        long expiresAt = clock.instant().plus(LIFETIME).getEpochSecond();
        String value = expiresAt + "\n" + uri.toASCIIString();
        String payload = ENCODER.encodeToString(value.getBytes(StandardCharsets.US_ASCII));
        return payload + "." + ENCODER.encodeToString(signature(payload));
    }

    URI resolve(String ref) throws ExpiredException {
        if (ref == null || !FORMAT.matcher(ref).matches()) {
            throw new IllegalArgumentException("Invalid reference");
        }
        int separator = ref.indexOf('.');
        String payload = ref.substring(0, separator);
        byte[] expected = ENCODER.encode(signature(payload));
        byte[] supplied = ref.substring(separator + 1).getBytes(StandardCharsets.US_ASCII);
        if (!MessageDigest.isEqual(expected, supplied)) {
            throw new IllegalArgumentException("Invalid reference signature");
        }

        String value = new String(DECODER.decode(payload), StandardCharsets.US_ASCII);
        int newline = value.indexOf('\n');
        long expiresAt = Long.parseLong(value.substring(0, newline));
        if (clock.instant().getEpochSecond() >= expiresAt) {
            throw new ExpiredException();
        }
        return URI.create(value.substring(newline + 1));
    }

    private byte[] signature(String payload) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            return mac.doFinal(payload.getBytes(StandardCharsets.US_ASCII));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Download reference signer unavailable", exception);
        }
    }

    static final class ExpiredException extends Exception {
    }
}
