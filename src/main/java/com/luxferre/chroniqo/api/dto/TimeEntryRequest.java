package com.luxferre.chroniqo.api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Payload for creating or updating a time entry. Semantic validation (future
 * dates, overlaps, break length, ...) is performed by the service layer.
 */
public record TimeEntryRequest(@NotNull LocalDate date,
                               @NotNull LocalTime startTime,
                               @Schema(nullable = true) LocalTime endTime,
                               @Schema(nullable = true) Integer breakMinutes,
                               @Schema(nullable = true) @Size(max = 500) String notes) {
}
