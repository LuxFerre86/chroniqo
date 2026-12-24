package com.luxferre.chroniqo.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;

/**
 * A custom day off of the current user.
 *
 * @param id        identifier
 * @param name      display name, e.g. "Bridge day"
 * @param startDate first day (inclusive)
 * @param endDate   last day (inclusive)
 * @param recurring whether the entry repeats every year
 */
public record CustomHolidayDTO(@NotNull String id, @NotNull String name, @NotNull LocalDate startDate, @NotNull LocalDate endDate, @NotNull boolean recurring) {
}
