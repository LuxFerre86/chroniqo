package com.luxferre.chroniqo.api.dto;

import jakarta.validation.constraints.NotBlank;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Payload for {@code DELETE /api/me}.
 *
 * @param password the user's current plain-text password as confirmation
 * @param totpCode second-factor code (TOTP or recovery code), required when
 *                 the account has two-factor authentication enabled
 */
public record DeleteAccountRequest(@NotBlank String password,
                                   @Schema(nullable = true) String totpCode) {
}
