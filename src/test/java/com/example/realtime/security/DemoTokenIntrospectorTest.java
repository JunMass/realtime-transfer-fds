package com.example.realtime.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.oauth2.server.resource.introspection.BadOpaqueTokenException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import static org.assertj.core.api.Assertions.*;

class DemoTokenIntrospectorTest {
    static final String READER = "r".repeat(64);
    static final String OPERATOR = "o".repeat(64);

    static String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    @Test void mapsRolesWithoutPuttingSecretsInPrincipal() {
        var verifier = new DemoTokenIntrospector(hash(READER), hash(OPERATOR));
        for (String token : new String[]{READER, OPERATOR}) {
            var principal = verifier.introspect(token);
            assertThat(principal.getAuthorities()).extracting("authority")
                    .containsExactly(token.equals(READER) ? "ROLE_READER" : "ROLE_OPERATOR");
            assertThat(principal.getAttributes().toString()).doesNotContain(token, hash(token));
            assertThat(principal.getName()).startsWith("demo-");
        }
    }

    @ParameterizedTest @NullAndEmptySource @ValueSource(strings = {"bad-secret", "  ", "not-a-digest"})
    void rejectsMissingOrMalformedDigestsWithoutEchoingInput(String value) {
        assertThatThrownBy(() -> new DemoTokenIntrospector(value, hash(OPERATOR)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Two valid SHA-256 demo credential digests are required for web startup");
        assertThatThrownBy(() -> new DemoTokenIntrospector(hash(READER), value))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test void rejectsEqualDigestsEvenWithDifferentHexCase() {
        assertThatThrownBy(() -> new DemoTokenIntrospector(hash(READER), hash(READER).toUpperCase()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest @NullAndEmptySource @ValueSource(strings = {"short-secret", "token with spaces"})
    void rejectsMalformedTokens(String token) {
        assertThatThrownBy(() -> new DemoTokenIntrospector(hash(READER), hash(OPERATOR)).introspect(token))
                .isInstanceOf(BadOpaqueTokenException.class).hasMessage("Invalid demo credential");
    }

    @Test void rejectsUnknownOversizedAndPreviouslyRotatedTokens() {
        var verifier = new DemoTokenIntrospector(hash("n".repeat(64)), hash(OPERATOR));
        for (String token : new String[]{READER, "x".repeat(64), "x".repeat(129)}) {
            assertThatThrownBy(() -> verifier.introspect(token)).isInstanceOf(BadOpaqueTokenException.class);
        }
    }
}
