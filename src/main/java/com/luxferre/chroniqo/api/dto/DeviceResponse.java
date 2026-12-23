package com.luxferre.chroniqo.api.dto;

import com.luxferre.chroniqo.model.RememberMeToken;

import java.time.LocalDateTime;

/**
 * One remembered device ("series") of the authenticated user.
 *
 * @param id          the opaque device identifier (the token series)
 * @param label       human-readable device description, or {@code null} when
 *                    the login user-agent was unknown
 * @param lastUsedAt  when the device last authenticated with its cookie
 * @param current     whether this device performed the current request
 */
public record DeviceResponse(String id,
                             String label,
                             LocalDateTime lastUsedAt,
                             boolean current) {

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
