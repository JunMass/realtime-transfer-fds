package com.example.realtime.security;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.DefaultOAuth2AuthenticatedPrincipal;
import org.springframework.security.oauth2.core.OAuth2AuthenticatedPrincipal;
import org.springframework.security.oauth2.server.resource.introspection.BadOpaqueTokenException;
import org.springframework.security.oauth2.server.resource.introspection.OpaqueTokenIntrospector;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/** Local, shared demo credentials; not a customer identity or an OAuth authorization server. */
public final class DemoTokenIntrospector implements OpaqueTokenIntrospector {
    private final byte[] readerHash;
    private final byte[] operatorHash;

    public DemoTokenIntrospector(String readerHash, String operatorHash) {
        this.readerHash = parseHash(readerHash);
        this.operatorHash = parseHash(operatorHash);
        if (MessageDigest.isEqual(this.readerHash, this.operatorHash)) {
            throw new IllegalArgumentException("Demo credential digests must be distinct");
        }
    }

    @Override
    public OAuth2AuthenticatedPrincipal introspect(String token) {
        if (token == null || !token.matches("[A-Za-z0-9_-]{43,128}")) {
            throw new BadOpaqueTokenException("Invalid demo credential");
        }
        byte[] digest = digest(token);
        // Compare both roles without an early return. Never put the credential in principal attributes.
        boolean reader = MessageDigest.isEqual(readerHash, digest);
        boolean operator = MessageDigest.isEqual(operatorHash, digest);
        if (!reader && !operator) {
            throw new BadOpaqueTokenException("Invalid demo credential");
        }
        String role = operator ? "OPERATOR" : "READER";
        return new DefaultOAuth2AuthenticatedPrincipal("demo-" + role.toLowerCase(java.util.Locale.ROOT),
                Map.of("sub", "demo-" + role.toLowerCase(java.util.Locale.ROOT)),
                List.of(new SimpleGrantedAuthority("ROLE_" + role)));
    }

    private static byte[] parseHash(String value) {
        if (value == null || !value.matches("[0-9a-fA-F]{64}")) {
            // Do not include the supplied value in startup exceptions/binding errors.
            throw new IllegalArgumentException("Two valid SHA-256 demo credential digests are required for web startup");
        }
        return HexFormat.of().parseHex(value);
    }

    private static byte[] digest(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 unavailable");
        }
    }
}
