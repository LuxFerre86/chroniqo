package com.luxferre.chroniqo.api.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Payload for {@code POST /api/auth/2fa/verify}: the second-factor code
 * (TOTP or recovery code) completing a pending two-factor login.
 *
 * @param code the TOTP or recovery code entered by the user
 */
public record TwoFactorVerifyRequest(@NotBlank String code) {
}
