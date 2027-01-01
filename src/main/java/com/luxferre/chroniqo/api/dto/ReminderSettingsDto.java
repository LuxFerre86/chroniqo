package com.luxferre.chroniqo.api.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.LocalTime;

/**
 * Reminder preferences of the current user; also used as the response body.
 *
 * @param startTime wall-clock time ("HH:mm") from which the start reminder may fire
 * @param weekSummaryTime wall-clock time ("HH:mm") from which the weekly summary may fire on Friday
 */
public record ReminderSettingsDto(@NotNull boolean startEnabled,
                                  @NotNull LocalTime startTime,
                                  @NotNull boolean endEnabled,
                                  @NotNull @Min(1) @Max(24) int endAfterHours,
                                  @NotNull boolean weekSummaryEnabled,
                                  @NotNull LocalTime weekSummaryTime) {
}
