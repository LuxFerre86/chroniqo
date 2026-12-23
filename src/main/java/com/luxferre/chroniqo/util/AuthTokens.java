package com.luxferre.chroniqo.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Generation and hashing of one-time authentication tokens (email
 * verification, password reset).
 *
 * <p>Tokens are random UUIDs that are only ever delivered to the user by
 * email. The database stores exclusively their SHA-256 hash (lowercase hex),
 * so a leaked database dump cannot be used to take over accounts while a
 * token is still valid. This standard applies to all authentication tokens.
 *
 * @author Luxferre86
 * @since 23.12.2026
 */
public final class AuthTokens {

    private AuthTokens() {
    }

    /**
     * Generates a new random one-time token to be delivered to the user by
     * email.
     *
     * @return a fresh 122-bit random token (UUID format)
     */
    public static String newToken() {
        return UUID.randomUUID().toString();
    }

    /**
     * Returns the SHA-256 hash of the given token as 64 lowercase hex
     * characters, in the exact form stored in the database.
     *
     * @param token the plaintext token; may be {@code null} or blank
     * @return the lowercase hex SHA-256 hash, or {@code null} if the token is
     *         {@code null} or blank (so a lookup can never match an empty
     *         column)
     */
    public static String sha256Hex(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            // The Java specification requires every platform to support SHA-256.
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }
}
