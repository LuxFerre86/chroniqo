package com.luxferre.chroniqo.api.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Payload for {@code POST /api/me/totp/enable}: the current code from the
 * authenticator app that confirms the started setup.
 *
 * @param code the current TOTP code from the authenticator app
 */
public record TotpEnableRequest(@NotBlank String code) {
}
