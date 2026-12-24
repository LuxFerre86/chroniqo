package com.luxferre.chroniqo.util;

import java.io.ByteArrayOutputStream;

/**
 * RFC 4648 Base32 encoding as required for TOTP secrets shared with
 * authenticator apps (AUTH-2).
 *
 * <p>Encoding produces the unpadded uppercase alphabet {@code A–Z} and
 * {@code 2–7} for the {@code otpauth://} URI and manual entry; decoding is
 * lenient (case, spaces, dashes and padding) for robustness. The raw secret
 * bytes are kept encrypted on the server.
 *
 * @author Luxferre86
 * @since 23.12.2026
 */
public final class Base32 {

    private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";

    private Base32() {
    }

    /**
     * Encodes the given bytes as unpadded uppercase Base32.
     *
     * @param data the bytes to encode; must not be {@code null}
     * @return the Base32 representation without padding characters
     */
    public static String encode(byte[] data) {
        StringBuilder builder = new StringBuilder((data.length * 8 + 4) / 5);
        int buffer = 0;
        int bits = 0;
        for (byte b : data) {
            buffer = (buffer << 8) | (b & 0xFF);
            bits += 8;
            while (bits >= 5) {
                builder.append(ALPHABET.charAt((buffer >> (bits - 5)) & 31));
                bits -= 5;
            }
        }
        if (bits > 0) {
            builder.append(ALPHABET.charAt((buffer << (5 - bits)) & 31));
        }
        return builder.toString();
    }

    /**
     * Decodes a Base32 string (any case, spaces and dashes ignored, padding
     * accepted) back into bytes.
     *
     * @param encoded the Base32 representation
     * @return the decoded bytes
     * @throws IllegalArgumentException if the string contains characters
     *                                  outside the Base32 alphabet
     */
    public static byte[] decode(String encoded) {
        String normalized = encoded.toUpperCase().replace(" ", "").replace("-", "").replace("=", "");
        ByteArrayOutputStream out = new ByteArrayOutputStream((normalized.length() * 5) / 8);
        int buffer = 0;
        int bits = 0;
        for (char c : normalized.toCharArray()) {
            int value = ALPHABET.indexOf(c);
            if (value < 0) {
                throw new IllegalArgumentException("Invalid Base32 character: " + c);
            }
            buffer = (buffer << 5) | value;
            bits += 5;
            if (bits >= 8) {
                out.write((buffer >> (bits - 8)) & 0xFF);
                bits -= 8;
            }
        }
        return out.toByteArray();
    }
}
