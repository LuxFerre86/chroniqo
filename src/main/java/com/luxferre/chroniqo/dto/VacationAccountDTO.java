package com.luxferre.chroniqo.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Vacation account of one calendar year in whole days.
 *
 * @param year        the calendar year
 * @param entitlement the annual entitlement
 * @param taken       vacation days up to and including today
 * @param planned     vacation days after today
 * @param remaining   entitlement minus taken and planned; negative when overbooked
 */
public record VacationAccountDTO(@NotNull int year, @NotNull int entitlement, @NotNull int taken, @NotNull int planned, @NotNull int remaining) {
}
