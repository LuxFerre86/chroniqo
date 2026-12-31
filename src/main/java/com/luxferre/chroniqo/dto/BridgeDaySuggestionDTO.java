package com.luxferre.chroniqo.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.List;

/**
 * A bridge-day suggestion: booking the range between two blocks of days that
 * are already free merges everything into one continuous free period at the
 * cost of only the booked days.
 *
 * @param startDate    first day of the range to book
 * @param endDate      last day of the range to book
 * @param vacationDays cost of the suggestion in vacation days
 * @param freeDays     yield: length of the resulting continuous free period in days
 * @param bookable     whether the cost stays within the remaining vacation entitlement of the year
 * @param holidayNames localized names of the public and custom holidays inside the free period
 */
public record BridgeDaySuggestionDTO(
        @NotNull LocalDate startDate,
        @NotNull LocalDate endDate,
        @NotNull int vacationDays,
        @NotNull int freeDays,
        @NotNull boolean bookable,
        @NotNull List<String> holidayNames) {
}
