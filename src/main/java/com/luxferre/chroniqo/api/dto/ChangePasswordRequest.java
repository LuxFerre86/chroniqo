package com.luxferre.chroniqo.api.dto;

import com.luxferre.chroniqo.util.StrongPassword;
import jakarta.validation.constraints.NotBlank;

/**
 * Payload for {@code PUT /api/me/password}.
 *
 * @param currentPassword the user's current plain-text password
 * @param newPassword     the desired new plain-text password
 * @param totpCode        second-factor code (TOTP or recovery code), required when
 *                        the account has two-factor authentication enabled
 */
public record ChangePasswordRequest(@NotBlank String currentPassword,
                                    @StrongPassword String newPassword,
                                    String totpCode) {
}
