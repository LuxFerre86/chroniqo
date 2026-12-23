package com.luxferre.chroniqo.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link AuthTokens}.
 *
 * @author Luxferre86
 * @since 23.12.2026
 */
class AuthTokensTest {

    @Test
    void sha256Hex_computesWellKnownDigest() {
        // SHA-256 of "abc" (NIST test vector)
        assertThat(AuthTokens.sha256Hex("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    void sha256Hex_returns64LowercaseHexChars() {
        String token = AuthTokens.newToken();

        assertThat(AuthTokens.sha256Hex(token))
                .hasSize(64)
                .matches("[0-9a-f]{64}");
    }

    @Test
    void sha256Hex_isDeterministicAndInputSensitive() {
        String token = AuthTokens.newToken();

        assertThat(AuthTokens.sha256Hex(token)).isEqualTo(AuthTokens.sha256Hex(token));
        assertThat(AuthTokens.sha256Hex(token)).isNotEqualTo(AuthTokens.sha256Hex(token + "x"));
    }

    @Test
    void sha256Hex_nullOrBlank_returnsNull() {
        assertThat(AuthTokens.sha256Hex(null)).isNull();
        assertThat(AuthTokens.sha256Hex("")).isNull();
        assertThat(AuthTokens.sha256Hex("   ")).isNull();
    }

    @Test
    void newToken_isUuidAndUnique() {
        String first = AuthTokens.newToken();
        String second = AuthTokens.newToken();

        assertThat(first).matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
        assertThat(second).isNotEqualTo(first);
    }
}
