package com.luxferre.chroniqo.api.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Payload for {@code POST /api/me/totp/disable}: the current password and a
 * valid second-factor code (TOTP or recovery code) confirm the deactivation.
 *
 * @param password the user's current plain-text password
 * @param code     the second-factor code (TOTP or recovery code)
 */
public record TotpDisableRequest(@NotBlank String password,
                                 @NotBlank String code) {
}
