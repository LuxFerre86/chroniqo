package com.luxferre.chroniqo.api.dto;

import com.luxferre.chroniqo.model.RememberMeToken;

import java.time.LocalDateTime;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/**
 * One remembered device ("series") of the authenticated user.
 *
 * @param id          the opaque device identifier (the token series)
 * @param label       human-readable device description, or {@code null} when
 *                    the login user-agent was unknown
 * @param lastUsedAt  when the device last authenticated with its cookie
 * @param current     whether this device performed the current request
 */
public record DeviceResponse(@NotNull String id,
                             @Schema(nullable = true) String label,
                             @NotNull LocalDateTime lastUsedAt,
                             @NotNull boolean current) {

    /**
     * Maps a stored remember-me token to its API representation.
     *
     * @param token   the stored token
     * @param current whether the token is the current device's one
     * @return the device response
     */
    public static DeviceResponse of(RememberMeToken token, boolean current) {
        return new DeviceResponse(token.getSeries(), token.getDeviceLabel(), token.getLastUsed(), current);
    }
}
