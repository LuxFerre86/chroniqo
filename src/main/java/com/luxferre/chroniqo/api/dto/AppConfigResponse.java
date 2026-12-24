package com.luxferre.chroniqo.api.dto;

import jakarta.validation.constraints.NotNull;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Public application configuration needed by the frontend before login.
 *
 * @param appName             display name of the application
 * @param version             application version
 * @param registrationEnabled whether self-registration is currently allowed
 * @param passwordPolicy      the password rules enforced by the server
 * @param pushPublicKey       VAPID public key for Web Push, {@code null} when push reminders are not configured
 * @param twoFactorAvailable  whether TOTP two-factor authentication is available on this server
 */
public record AppConfigResponse(@NotNull String appName,
                                @Schema(nullable = true) String version,
                                @NotNull boolean registrationEnabled,
                                @NotNull PasswordPolicy passwordPolicy,
                                @Schema(nullable = true) String pushPublicKey,
                                boolean twoFactorAvailable) {

    /**
     * Password rules mirrored by the frontend for instant feedback.
     *
     * @param minLength    minimum password length
     * @param maxLength    maximum password length
     * @param specialChars accepted special characters
     */
    public record PasswordPolicy(@NotNull int minLength, @NotNull int maxLength, @NotNull String specialChars) {
    }
}
