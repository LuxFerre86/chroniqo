package com.luxferre.chroniqo.api.dto;

import java.util.List;

import jakarta.validation.constraints.NotNull;

/**
 * Result of {@code POST /api/me/totp/enable}: the ten plaintext recovery
 * codes, shown to the user exactly once. Only their SHA-256 hashes are stored
 * server-side.
 *
 * @param recoveryCodes the single-use fallback codes in {@code XXXX-XXXX} format
 */
public record TotpEnabledResponse(@NotNull List<String> recoveryCodes) {
}
