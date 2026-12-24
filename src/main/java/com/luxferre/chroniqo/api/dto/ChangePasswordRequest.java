package com.luxferre.chroniqo.api.dto;

import com.luxferre.chroniqo.util.StrongPassword;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Payload for {@code PUT /api/me/password}.
 *
 * @param currentPassword the user's current plain-text password
 * @param newPassword     the desired new plain-text password
 * @param totpCode        second-factor code (TOTP or recovery code), required when
 *                        the account has two-factor authentication enabled
 */
public record ChangePasswordRequest(@NotBlank String currentPassword,
                                    @NotNull @StrongPassword String newPassword,
                                    @Schema(nullable = true) String totpCode) {
}
