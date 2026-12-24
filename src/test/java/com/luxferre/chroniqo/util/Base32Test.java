package com.luxferre.chroniqo.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests the RFC 4648 vectors and round-tripping of the Base32 codec used for
 * TOTP secrets.
 */
@DisplayName("Base32")
class Base32Test {

    @Test
    void encode_matchesRfc4648Vectors() {
        assertThat(Base32.encode("".getBytes(StandardCharsets.US_ASCII))).isEmpty();
        assertThat(Base32.encode("f".getBytes(StandardCharsets.US_ASCII))).isEqualTo("MY");
        assertThat(Base32.encode("fo".getBytes(StandardCharsets.US_ASCII))).isEqualTo("MZXQ");
        assertThat(Base32.encode("foo".getBytes(StandardCharsets.US_ASCII))).isEqualTo("MZXW6");
        assertThat(Base32.encode("foob".getBytes(StandardCharsets.US_ASCII))).isEqualTo("MZXW6YQ");
        assertThat(Base32.encode("fooba".getBytes(StandardCharsets.US_ASCII))).isEqualTo("MZXW6YTB");
        assertThat(Base32.encode("foobar".getBytes(StandardCharsets.US_ASCII))).isEqualTo("MZXW6YTBOI");
    }

    @Test
    void encode_producesUppercaseUnpaddedAlphabet() {
        String encoded = Base32.encode(new byte[20]);
        assertThat(encoded).hasSize(32);
        assertThat(encoded).matches("[A-Z2-7]+");
    }

    @Test
    void decode_roundTripsArbitraryBytes() {
        for (int length = 0; length <= 25; length++) {
            byte[] data = new byte[length];
            new java.security.SecureRandom().nextBytes(data);
            assertThat(Base32.decode(Base32.encode(data))).isEqualTo(data);
        }
    }

    @Test
    void decode_isLenientAboutCaseSeparatorsAndPadding() {
        assertThat(Base32.decode("mzxw6ytboi")).isEqualTo("foobar".getBytes(StandardCharsets.US_ASCII));
        assertThat(Base32.decode("MZXW6-YTBOI")).isEqualTo("foobar".getBytes(StandardCharsets.US_ASCII));
        assertThat(Base32.decode("MZXW6YTBOI====")).isEqualTo("foobar".getBytes(StandardCharsets.US_ASCII));
    }

    @Test
    void decode_rejectsForeignCharacters() {
        assertThatThrownBy(() -> Base32.decode("MZXW6@TBOI"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void encode_producesDecodableSecretsForBase64Keys() {
        String key = Base64.getEncoder().encodeToString(new byte[32]);
        assertThat(key).isNotBlank();
        // Sanity: the encoder used for TOTP secrets round-trips through decode.
        byte[] secret = new byte[]{0, 1, 2, 126, 127, (byte) 128, (byte) 255};
        assertThat(Base32.decode(Base32.encode(secret))).isEqualTo(secret);
    }
}
