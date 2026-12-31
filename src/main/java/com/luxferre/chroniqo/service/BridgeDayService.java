package com.luxferre.chroniqo.service;

import com.luxferre.chroniqo.dto.BridgeDaySuggestionDTO;
import com.luxferre.chroniqo.i18n.Messages;
import com.luxferre.chroniqo.model.Absence;
import com.luxferre.chroniqo.model.TimeEntry;
import com.luxferre.chroniqo.model.User;
import com.luxferre.chroniqo.repository.AbsenceRepository;
import com.luxferre.chroniqo.repository.TimeEntryRepository;
import com.luxferre.chroniqo.service.user.UserService;
import de.focus_shift.jollyday.core.Holiday;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Year;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Derives bridge-day suggestions from the user's calendar: ranges of working
 * days that, when booked as vacation, merge the surrounding free days
 * (weekends, public and custom holidays, existing absences) into one long
 * continuous free period.
 *
 * <p>Days with booked working time can never become part of a suggestion,
 * because vacation cannot be booked over them. Suggestions with the same cost
 * and yield are interchangeable, so only the most useful representative of
 * each cost/yield combination is returned — the one anchored on a holiday,
 * otherwise the earliest. The remaining-vacation check marks a suggestion
 * {@code bookable} only when its cost stays within the vacation days left in
 * the suggestion's year.
 *
 * @author Luxferre86
 * @since 28.12.2026
 */
@Service
@RequiredArgsConstructor
public class BridgeDayService {

    /** Bridges that would cost more vacation days than this are not suggested. */
    static final int MAX_VACATION_DAYS = 5;

    /** Maximum number of returned suggestions, best first. */
    static final int MAX_SUGGESTIONS = 8;

    private final VacationService vacationService;
    private final CustomHolidayService customHolidayService;
    private final PublicHolidayService publicHolidayService;
    private final AbsenceRepository absenceRepository;
    private final TimeEntryRepository timeEntryRepository;
    private final UserService userService;
    private final Clock clock;

    /**
     * Returns the bridge-day suggestions of the current user for a year,
     * highest efficiency first. Only days from today onwards are considered;
     * a year that lies completely in the past yields no suggestions.
     *
     * @param year the calendar year to plan
     * @return at most {@value #MAX_SUGGESTIONS} suggestions; never {@code null}
     */
    @Transactional(readOnly = true)
    public List<BridgeDaySuggestionDTO> getSuggestions(int year) {
        User user = userService.getCurrentUser();
        LocalDate today = LocalDate.now(clock);
        Year planningYear = Year.of(year);
        LocalDate rangeEnd = planningYear.atDay(planningYear.length());
        if (rangeEnd.isBefore(today)) {
            return List.of();
        }
        LocalDate rangeStart = planningYear.atDay(1).isBefore(today) ? today : planningYear.atDay(1);

        List<PlannedDay> days = calendar(user, rangeStart, rangeEnd);
        int remainingVacation = vacationService.getAccount(year).remaining();

        List<Candidate> candidates = candidates(days, remainingVacation);
        candidates.sort((first, second) -> {
            int byEfficiency = Double.compare(second.efficiency(), first.efficiency());
            if (byEfficiency != 0) {
                return byEfficiency;
            }
            int byYield = Integer.compare(second.dto().freeDays(), first.dto().freeDays());
            if (byYield != 0) {
                return byYield;
            }
            int byHoliday = Boolean.compare(second.hasHoliday(), first.hasHoliday());
            if (byHoliday != 0) {
                return byHoliday;
            }
            return first.dto().startDate().compareTo(second.dto().startDate());
        });
        // Suggestions with the same cost and yield are interchangeable for the
        // user; the holiday-anchored representative (see sort) wins the slot.
        List<BridgeDaySuggestionDTO> best = new ArrayList<>();
        Set<Signature> seen = new HashSet<>();
        for (Candidate candidate : candidates) {
            if (best.size() >= MAX_SUGGESTIONS) {
                break;
            }
            BridgeDaySuggestionDTO dto = candidate.dto();
            if (seen.add(new Signature(dto.vacationDays(), dto.freeDays()))) {
                best.add(dto);
            }
        }
        return best;
    }

    /**
     * Classifies every day of the range for planning: days with booked working
     * time are worked, days requiring no work are free (weekends, holidays,
     * existing absences) and the remaining working days are bookable.
     *
     * @param user       the user whose calendar is classified
     * @param rangeStart first day of the range (inclusive)
     * @param rangeEnd   last day of the range (inclusive)
     * @return one entry per day, in chronological order
     */
    private List<PlannedDay> calendar(User user, LocalDate rangeStart, LocalDate rangeEnd) {
        CalendarView view = new CalendarView(
                user.getWorkingDaysOrDefault(),
                customHolidayService.getDays(user, rangeStart, rangeEnd),
                publicHolidayNames(user, rangeStart, rangeEnd),
                absenceRepository.findByUserAndDateBetween(user, rangeStart, rangeEnd).stream()
                        .map(Absence::getDate)
                        .collect(Collectors.toSet()),
                timeEntryRepository.findByUserAndDateBetween(user, rangeStart, rangeEnd).stream()
                        .map(TimeEntry::getDate)
                        .collect(Collectors.toSet()));
        return rangeStart.datesUntil(rangeEnd.plusDays(1))
                .map(view::day)
                .toList();
    }

    /**
     * Resolves the localized display name of every public holiday in the
     * range. Returns an empty map when automatic holiday detection is disabled
     * for the user.
     *
     * @param user       the owner of the calendar
     * @param rangeStart first day of the range (inclusive)
     * @param rangeEnd   last day of the range (inclusive)
     * @return public holiday date to localized display name
     */
    private Map<LocalDate, String> publicHolidayNames(User user, LocalDate rangeStart, LocalDate rangeEnd) {
        if (user.getCountryCode() == null) {
            return Map.of();
        }
        Map<LocalDate, String> names = new HashMap<>();
        for (int year = rangeStart.getYear(); year <= rangeEnd.getYear(); year++) {
            for (Holiday holiday : publicHolidayService.getHolidaysNew(user.getCountryCode(), user.getSubdivisionCode(), Year.of(year))) {
                names.put(holiday.getActualDate(), holiday.getDescription(Messages.currentLocale()));
            }
        }
        return names;
    }

    /**
     * Generates the candidate suggestions of a classified calendar: every
     * contiguous bookable sub-range of at most {@value #MAX_VACATION_DAYS}
     * days that connects free days on at least one side.
     *
     * @param days              the classified calendar days in chronological order
     * @param remainingVacation vacation days still available in the planned year
     * @return candidates in generation order; sorting and limiting happen in {@link #getSuggestions(int)}
     */
    private List<Candidate> candidates(List<PlannedDay> days, int remainingVacation) {
        int size = days.size();
        // freeRunEndingAt[i] / freeRunStartingAt[i]: length of the free run
        // ending at / starting at index i, 0 when the day itself is not free.
        int[] freeRunEndingAt = new int[size];
        int[] freeRunStartingAt = new int[size];
        for (int i = 0; i < size; i++) {
            freeRunEndingAt[i] = days.get(i).state() == DayState.FREE ? 1 + (i > 0 ? freeRunEndingAt[i - 1] : 0) : 0;
        }
        for (int i = size - 1; i >= 0; i--) {
            freeRunStartingAt[i] = days.get(i).state() == DayState.FREE ? 1 + (i + 1 < size ? freeRunStartingAt[i + 1] : 0) : 0;
        }

        List<Candidate> candidates = new ArrayList<>();
        int index = 0;
        while (index < size) {
            if (days.get(index).state() != DayState.BOOKABLE) {
                index++;
                continue;
            }
            int runStart = index;
            while (index < size && days.get(index).state() == DayState.BOOKABLE) {
                index++;
            }
            int runEnd = index - 1;
            for (int from = runStart; from <= runEnd; from++) {
                for (int to = from; to <= runEnd && to - from + 1 <= MAX_VACATION_DAYS; to++) {
                    int left = from > 0 ? freeRunEndingAt[from - 1] : 0;
                    int right = to < size - 1 ? freeRunStartingAt[to + 1] : 0;
                    int cost = to - from + 1;
                    int freeDays = left + cost + right;
                    if (freeDays == cost) {
                        continue;
                    }
                    List<String> names = holidayNames(days, from - left, to + right);
                    BridgeDaySuggestionDTO dto = new BridgeDaySuggestionDTO(
                            days.get(from).date(),
                            days.get(to).date(),
                            cost,
                            freeDays,
                            cost <= remainingVacation,
                            names);
                    candidates.add(new Candidate(dto, (double) freeDays / cost, !names.isEmpty()));
                }
            }
        }
        return candidates;
    }

    /**
     * Collects the localized names of the holidays inside the free period, in
     * chronological order without duplicates.
     *
     * @param days the classified calendar days
     * @param from first index of the free period (inclusive)
     * @param to   last index of the free period (inclusive)
     * @return the distinct holiday names of the period
     */
    private static List<String> holidayNames(List<PlannedDay> days, int from, int to) {
        Set<String> names = new LinkedHashSet<>();
        for (int i = from; i <= to; i++) {
            String name = days.get(i).holidayName();
            if (name != null) {
                names.add(name);
            }
        }
        return List.copyOf(names);
    }

    /** Planning state of a single calendar day. */
    private enum DayState {
        /** Requires no work: weekend, public/custom holiday or existing absence. */
        FREE,
        /** Working day without holiday or booking: can be turned into vacation. */
        BOOKABLE,
        /** Working time already booked: cannot be turned into vacation. */
        WORKED
    }

    /**
     * One classified calendar day.
     *
     * @param date        the calendar day
     * @param state       the planning state of the day
     * @param holidayName localized holiday name, or {@code null} when the day is no holiday
     */
    private record PlannedDay(LocalDate date, DayState state, String holidayName) {
    }

    /**
     * Immutable snapshot of the calendar data the day classification is based
     * on.
     *
     * @param workingDays the user's configured working days
     * @param customDays  the user's custom days off, date to display name
     * @param publicDays  the public holidays, date to localized display name
     * @param absentDays  the dates with an existing absence of any type
     * @param workedDays  the dates with booked working time
     */
    private record CalendarView(
            Set<DayOfWeek> workingDays,
            Map<LocalDate, String> customDays,
            Map<LocalDate, String> publicDays,
            Set<LocalDate> absentDays,
            Set<LocalDate> workedDays) {

        /**
         * Classifies a single day of the calendar.
         *
         * @param date the day to classify
         * @return the planning state of the day including its holiday name
         */
        PlannedDay day(LocalDate date) {
            if (workedDays.contains(date)) {
                return new PlannedDay(date, DayState.WORKED, null);
            }
            // Public holidays win over custom days off falling on the same date.
            String holidayName = publicDays.containsKey(date) ? publicDays.get(date) : customDays.get(date);
            if (!workingDays.contains(date.getDayOfWeek()) || holidayName != null || absentDays.contains(date)) {
                return new PlannedDay(date, DayState.FREE, holidayName);
            }
            return new PlannedDay(date, DayState.BOOKABLE, null);
        }
    }

    /**
     * A generated suggestion together with its sort keys (yield-to-cost ratio
     * and whether a holiday anchors the free period).
     *
     * @param dto        the suggestion
     * @param efficiency the yield-to-cost ratio of the suggestion
     * @param hasHoliday whether the free period contains a named holiday
     */
    private record Candidate(BridgeDaySuggestionDTO dto, double efficiency, boolean hasHoliday) {
    }

    /**
     * Deduplication key of a suggestion: cost and yield.
     *
     * @param vacationDays the cost of the suggestion
     * @param freeDays     the yield of the suggestion
     */
    private record Signature(int vacationDays, int freeDays) {
    }
}
