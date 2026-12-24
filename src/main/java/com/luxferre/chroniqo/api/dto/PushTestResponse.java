package com.luxferre.chroniqo.api.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Result counts of a test notification sent to the current user's devices.
 *
 * @param sent    devices whose push service accepted the message
 * @param failed  devices where delivery failed for another reason
 * @param removed stale devices that were removed from the account
 */
public record PushTestResponse(@NotNull int sent, @NotNull int failed, @NotNull int removed) {
}
