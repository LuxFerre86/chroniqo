package com.luxferre.chroniqo.api.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Result of {@code POST /api/me/totp/setup}: everything needed to enrol an
 * authenticator app. The secret is delivered once more for manual entry and
 * stays server-side encrypted.
 *
 * @param otpauthUri the {@code otpauth://totp/...} URI for the QR code
 * @param secret     the Base32 secret for manual entry
 * @param qrSvg      the QR code rendering the URI, as standalone SVG
 */
public record TotpSetupResponse(@NotNull String otpauthUri,
                                @NotNull String secret,
                                @NotNull String qrSvg) {
}
