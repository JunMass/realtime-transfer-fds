package com.example.realtime.fraud.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;

/** Shared operator secret, provisioned outside Git. This does not authenticate an individual operator. */
public final class FdsManualAuthorization {
    private FdsManualAuthorization() { }
    public static void verify(String expectedSha256, char[] supplied) {
        byte[] bytes = null;
        try {
            if (expectedSha256 == null || !expectedSha256.matches("[a-fA-F0-9]{64}")
                    || supplied == null || supplied.length < 32) throw new SecurityException("Manual authorization denied");
            bytes = new String(supplied).getBytes(StandardCharsets.UTF_8);
            if (!MessageDigest.isEqual(HexFormat.of().parseHex(expectedSha256),
                    MessageDigest.getInstance("SHA-256").digest(bytes))) {
                throw new SecurityException("Manual authorization denied");
            }
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 unavailable");
        } finally {
            if (supplied != null) Arrays.fill(supplied, '\0');
            if (bytes != null) Arrays.fill(bytes, (byte) 0);
        }
    }
}
