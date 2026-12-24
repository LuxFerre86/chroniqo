package com.luxferre.chroniqo.util;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

/**
 * AES-256-GCM encryption for small secrets at rest, used to store TOTP
 * secrets (AUTH-2) so that a leaked database dump alone cannot take over
 * accounts with two-factor authentication.
 *
 * <p>The encryption key comes from the {@code TOTP_ENCRYPTION_KEY}
 * environment variable as 32 bytes of Base64. Every {@link #encrypt(byte[])}
 * call uses a fresh random 12-byte initialisation vector, which is prepended
 * to the ciphertext; the whole blob is stored Base64 encoded in a single
 * column. Decryption verifies the GCM authentication tag, so tampered or
 * truncated ciphertext fails instead of returning garbage.
 *
 * @author Luxferre86
 * @since 23.12.2026
 */
public final class SecretCipher {

    /** Expected key length for AES-256 in bytes. */
    public static final int KEY_LENGTH_BYTES = 32;

    private static final int IV_LENGTH_BYTES = 12;
    private static final int TAG_LENGTH_BITS = 128;
    private static final String ALGORITHM = "AES/GCM/NoPadding";

    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    /**
     * Creates a cipher from a Base64 encoded AES-256 key.
     *
     * @param base64Key the Base64 encoded key; must decode to exactly
     *                  {@value #KEY_LENGTH_BYTES} bytes
     * @throws IllegalArgumentException if the key is null, not valid Base64 or
     *                                  has the wrong length
     */
    public SecretCipher(String base64Key) {
        if (base64Key == null || base64Key.isBlank()) {
            throw new IllegalArgumentException(
                    "TOTP encryption key is required but missing");
        }
        byte[] keyBytes;
        try {
            keyBytes = Base64.getDecoder().decode(base64Key);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("TOTP encryption key is not valid Base64", e);
        }
        if (keyBytes.length != KEY_LENGTH_BYTES) {
            throw new IllegalArgumentException(
                    "TOTP encryption key must be " + KEY_LENGTH_BYTES + " bytes (AES-256), got: "
                            + keyBytes.length);
        }
        this.key = new SecretKeySpec(keyBytes, "AES");
    }

    /**
     * Encrypts plaintext with a fresh random initialisation vector.
     *
     * @param plaintext the bytes to encrypt; must not be {@code null}
     * @return Base64(IV ‖ ciphertext ‖ tag) as stored in the database
     * @throws IllegalStateException if encryption fails (platform misconfiguration)
     */
    public String encrypt(byte[] plaintext) {
        byte[] iv = new byte[IV_LENGTH_BYTES];
        random.nextBytes(iv);
        try {
            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            byte[] ciphertext = cipher.doFinal(plaintext);
            return Base64.getEncoder().encodeToString(
                    ByteBuffer.allocate(iv.length + ciphertext.length).put(iv).put(ciphertext).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("TOTP secret encryption failed", e);
        }
    }

    /**
     * Decrypts a blob produced by {@link #encrypt(byte[])}.
     *
     * @param base64Cipher the Base64(IV ‖ ciphertext ‖ tag) blob
     * @return the decrypted plaintext bytes
     * @throws IllegalArgumentException if the blob is malformed, truncated or
     *                                  was tampered with
     */
    public byte[] decrypt(String base64Cipher) {
        byte[] blob;
        try {
            blob = Base64.getDecoder().decode(base64Cipher);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("TOTP secret ciphertext is not valid Base64", e);
        }
        if (blob.length <= IV_LENGTH_BYTES) {
            throw new IllegalArgumentException("TOTP secret ciphertext is truncated");
        }
        byte[] iv = Arrays.copyOfRange(blob, 0, IV_LENGTH_BYTES);
        byte[] ciphertext = Arrays.copyOfRange(blob, IV_LENGTH_BYTES, blob.length);
        try {
            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            return cipher.doFinal(ciphertext);
        } catch (GeneralSecurityException e) {
            throw new IllegalArgumentException(
                    "TOTP secret decryption failed (wrong key or tampered data)", e);
        }
    }
}
