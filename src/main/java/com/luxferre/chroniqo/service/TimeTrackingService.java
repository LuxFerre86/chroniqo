package com.luxferre.chroniqo.service;

import com.luxferre.chroniqo.dto.AbsenceRequest;
import com.luxferre.chroniqo.dto.TimeEntryDTO;
import com.luxferre.chroniqo.model.Absence;
import com.luxferre.chroniqo.model.AbsenceType;
import com.luxferre.chroniqo.model.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * Facade service that coordinates time entries and absences.
 *
 * <p>Provides a single entry point for UI-layer operations that involve both
 * time entries and absences, delegating to {@link TimeEntryService} and
 * {@link AbsenceService} respectively.
 *
 * @author Luxferre86
 * @since 01.03.2026
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class TimeTrackingService {

    private final TimeEntryService timeEntryService;
    private final AbsenceService absenceService;

    /**
     * Returns all time entries for the current user on a specific date.
     *
     * @param date the date to query
     * @return list of entries for the date
     */
    public List<TimeEntryDTO> getTimeEntries(LocalDate date) {
        return timeEntryService.getTimeEntries(date);
    }

    /**
     * Returns all time entries of the given user within the given date range.
     *
     * @param user      the user to read the entries for
     * @param startDate first day of the range (inclusive)
     * @param endDate   last day of the range (inclusive)
     * @return list of {@link TimeEntryDTO} records
     */
    public List<TimeEntryDTO> getTimeEntries(User user, LocalDate startDate, LocalDate endDate) {
        return timeEntryService.getTimeEntries(user, startDate, endDate);
    }

    /**
     * Returns all time entries for the current user within the given date range.
     *
     * @param startDate first day of the range (inclusive)
     * @param endDate   last day of the range (inclusive)
     * @return list of {@link TimeEntryDTO} records
     */
    public List<TimeEntryDTO> getTimeEntries(LocalDate startDate, LocalDate endDate) {
        return timeEntryService.getTimeEntries(startDate, endDate);
    }

    /**
     * Returns the absence record for the current user on the given date,
     * or {@code null} if none exists.
     *
     * @param date the date to query
     * @return the matching {@link com.luxferre.chroniqo.model.Absence}, or
     * {@code null}
     */
    public Absence getAbsence(LocalDate date) {
        return absenceService.getAbsence(date);
    }

    /**
     * Returns all absences of the given user within the given date range.
     *
     * @param user  the user to read the absences for
     * @param start first day of the range (inclusive)
     * @param end   last day of the range (inclusive)
     * @return list of {@link com.luxferre.chroniqo.model.Absence} records
     */
    public List<Absence> getAbsences(User user, LocalDate start, LocalDate end) {
        return absenceService.getAbsences(user, start, end);
    }

    /**
     * Returns all absences for the current user within the given date range.
     *
     * @param start first day of the range (inclusive)
     * @param end   last day of the range (inclusive)
     * @return list of {@link com.luxferre.chroniqo.model.Absence} records
     */
    public List<Absence> getAbsences(LocalDate start, LocalDate end) {
        log.info("Retrieving absences between {} and {}", start, end);
        return absenceService.getAbsences(start, end);
    }

    /**
     * Saves or updates a time entry for the current user.
     *
     * @param timeEntryDTO the time entry data to persist
     * @throws TimeEntryValidationException if validation fails
     */
    @Transactional
    public void saveEntry(TimeEntryDTO timeEntryDTO) {
        timeEntryService.saveEntry(timeEntryDTO);
    }

    /**
     * Deletes the time entry for the date carried in {@code timeEntryDTO}.
     *
     * @param timeEntryDTO identifies the entry to delete via its date
     */
    @Transactional
    public void deleteEntry(TimeEntryDTO timeEntryDTO) {
        timeEntryService.deleteEntry(timeEntryDTO);
    }

    /**
     * Saves absence records for the requested date range.
     *
     * @param absenceRequest the absence range and type to record
     */
    @Transactional
    public void saveAbsence(AbsenceRequest absenceRequest) {
        absenceService.saveAbsence(absenceRequest);
    }

    /**
     * Deletes absence records within the given date range (inclusive).
     *
     * @param startDate first day of the range (inclusive)
     * @param endDate   last day of the range (inclusive)
     * @param type      only absences of this type are removed; {@code null} removes all types
     */
    @Transactional
    public void deleteAbsences(LocalDate startDate, LocalDate endDate, AbsenceType type) {
        absenceService.deleteAbsences(startDate, endDate, type);
    }
}
