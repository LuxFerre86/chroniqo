package com.luxferre.chroniqo.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests the AES-256-GCM secret cipher used to store TOTP secrets at rest
 * (AUTH-2).
 */
@DisplayName("SecretCipher")
class SecretCipherTest {

    private static final String KEY = Base64.getEncoder().encodeToString(new byte[32]);

    @Test
    void encryptThenDecrypt_roundTripsPlaintext() {
        SecretCipher cipher = new SecretCipher(KEY);
        byte[] secret = "totp-secret-bytes".getBytes(StandardCharsets.UTF_8);

        String ciphertext = cipher.encrypt(secret);

        assertThat(cipher.decrypt(ciphertext)).isEqualTo(secret);
    }

    @Test
    void encrypt_usesFreshInitialisationVectorEveryTime() {
        SecretCipher cipher = new SecretCipher(KEY);
        byte[] secret = "same-plaintext".getBytes(StandardCharsets.UTF_8);

        String first = cipher.encrypt(secret);
        String second = cipher.encrypt(secret);

        assertThat(first).isNotEqualTo(second);
        assertThat(cipher.decrypt(first)).isEqualTo(secret);
        assertThat(cipher.decrypt(second)).isEqualTo(secret);
    }

    @Test
    void decrypt_rejectsTamperedCiphertext() {
        SecretCipher cipher = new SecretCipher(KEY);
        String ciphertext = cipher.encrypt("totp-secret-bytes".getBytes(StandardCharsets.UTF_8));

        byte[] blob = Base64.getDecoder().decode(ciphertext);
        blob[blob.length - 1] ^= 1; // flip one bit of the authentication tag

        assertThatThrownBy(() -> cipher.decrypt(Base64.getEncoder().encodeToString(blob)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void decrypt_rejectsWrongKey() {
        SecretCipher encryptingCipher = new SecretCipher(KEY);
        String ciphertext = encryptingCipher.encrypt("totp-secret-bytes".getBytes(StandardCharsets.UTF_8));

        byte[] otherKeyBytes = new byte[32];
        otherKeyBytes[0] = 1;
        SecretCipher otherCipher = new SecretCipher(Base64.getEncoder().encodeToString(otherKeyBytes));

        assertThatThrownBy(() -> otherCipher.decrypt(ciphertext))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void constructor_rejectsMissingBlankOrShortKeys() {
        assertThatThrownBy(() -> new SecretCipher(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SecretCipher("  ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SecretCipher("not-base64!!")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SecretCipher(Base64.getEncoder().encodeToString(new byte[16])))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void decrypt_rejectsTruncatedBlob() {
        SecretCipher cipher = new SecretCipher(KEY);
        assertThatThrownBy(() -> cipher.decrypt(Base64.getEncoder().encodeToString(new byte[8])))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
