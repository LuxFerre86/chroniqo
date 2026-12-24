package com.luxferre.chroniqo.api.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Payload for {@code PUT /api/vacation/entitlement}.
 */
public record VacationEntitlementRequest(@NotNull @Min(2000) @Max(2100) int year,
                                         @NotNull @Min(0) @Max(366) int days) {
}
