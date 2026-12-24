package com.luxferre.chroniqo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Data transfer object representing a single time entry.
 *
 * <p>Carries the mutable fields that the user can edit: date, start time,
 * end time, break duration in minutes, and an optional free-text note.
 * {@code endTime} may be {@code null} for an entry that has been started
 * but not yet completed.
 *
 * @author Luxferre86
 * @since 14.02.2026
 */
@Data
@NoArgsConstructor
public final class TimeEntryDTO {
    /** The entry identifier; always present in API responses. */
    @NotNull
    private String id;
    @NotNull
    private LocalDate date;
    @Schema(nullable = true)
    private LocalTime startTime;
    @Schema(nullable = true)
    private LocalTime endTime;
    @Schema(nullable = true)
    private Integer breakMinutes;
    @Schema(nullable = true)
    private String notes;

    public TimeEntryDTO(LocalDate date,
                        LocalTime startTime,
                        LocalTime endTime,
                        Integer breakMinutes,
                        String notes) {
        this(null, date, startTime, endTime, breakMinutes, notes);
    }

    public TimeEntryDTO(String id,
                        LocalDate date,
                        LocalTime startTime,
                        LocalTime endTime,
                        Integer breakMinutes,
                        String notes) {
        this.id = id;
        this.date = date;
        this.startTime = startTime;
        this.endTime = endTime;
        this.breakMinutes = breakMinutes;
        this.notes = notes;
    }
}
