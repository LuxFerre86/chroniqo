package com.luxferre.chroniqo.service;

import com.luxferre.chroniqo.i18n.Messages;
import com.luxferre.chroniqo.dto.AbsenceTypeDTO;
import com.luxferre.chroniqo.dto.DaySummaryDTO;
import com.luxferre.chroniqo.dto.TimeEntryDTO;
import com.luxferre.chroniqo.dto.WeeklyProgressDTO;
import com.luxferre.chroniqo.model.Absence;
import com.luxferre.chroniqo.model.User;
import com.luxferre.chroniqo.service.user.UserService;
import com.luxferre.chroniqo.util.WeekStart;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Computes aggregated time-tracking summaries for the dashboard and monthly
 * calendar view.
 *
 * <p>The central method is {@link #getSummary(LocalDate, LocalDate)}, which
 * joins time entries, absences, and public holidays for a date range and
 * produces one {@link DaySummaryDTO} per calendar day. Daily targets and
 * workday classification respect the user's configured working days and country
 * / subdivision for automatic public holiday detection.
 *
 * <p>Public holidays are resolved on the fly via {@link PublicHolidayService}
 * and never stored in the database. A manually recorded absence always takes
 * precedence over an automatically detected public holiday.
 *
 * @author Luxferre86
 * @since 28.02.2026
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SummaryService {

    /** Maximum number of past days the gap detection looks back for an open workday. */
    static final int OPEN_WORKDAY_LOOKBACK_DAYS = 14;

    private final TimeTrackingService timeTrackingService;
    private final UserService userService;
    private final PublicHolidayService publicHolidayService;
    private final CustomHolidayService customHolidayService;
    private final Clock clock;

    /**
     * Returns the summary for today.
     *
     * @return today's {@link DaySummaryDTO}, or {@code null} if no data is
     * available
     */
    public DaySummaryDTO getToday() {
        LocalDate today = LocalDate.now(clock);
        return getSummary(today, today).stream().findFirst().orElse(null);
    }

    /**
     * Returns summaries for every day of the current week. The first day of the
     * week depends on the country of the current user (see {@link WeekStart}),
     * e.g. Monday for most of Europe and Sunday for the US. Users without a
     * country start the week on Monday.
     *
     * @return list of {@link DaySummaryDTO}, one per day
     */
    public List<DaySummaryDTO> getCurrentWeek() {
        LocalDate today = LocalDate.now(clock);
        DayOfWeek firstDay = WeekStart.forCountry(userService.getCurrentUser().getCountryCode());
        LocalDate weekStart = today.with(TemporalAdjusters.previousOrSame(firstDay));
        LocalDate weekEnd = weekStart.plusDays(6);
        return getSummary(weekStart, weekEnd);
    }

    /**
     * Returns the running time balance from the first day of the current year
     * up to and including today.
     *
     * @return summed balance minutes for the current year-to-date period
     */
    public int getCurrentBalance() {
        LocalDate today = LocalDate.now(clock);
        LocalDate yearStart = today.with(TemporalAdjusters.firstDayOfYear());
        return getSummary(yearStart, today).stream()
                .mapToInt(DaySummaryDTO::balanceMinutes)
                .sum();
    }

    /**
     * Returns summaries for every calendar day in the given year.
     *
     * @param year the calendar year to summarize
     * @return list of {@link DaySummaryDTO}, one per day
     */
    public List<DaySummaryDTO> getSummary(int year) {
        LocalDate yearStart = Year.of(year).atMonth(1).atDay(1);
        LocalDate yearEnd = yearStart.with(TemporalAdjusters.lastDayOfYear());
        return getSummary(yearStart, yearEnd);
    }

    /**
     * Returns summaries for every calendar day between {@code startDate} and
     * {@code endDate} (inclusive).
     *
     * @param startDate first day of the range (inclusive)
     * @param endDate   last day of the range (inclusive)
     * @return list of {@link DaySummaryDTO}, one per day
     */
    public List<DaySummaryDTO> getSummary(LocalDate startDate, LocalDate endDate) {
        return getSummary(userService.getCurrentUser(), startDate, endDate);
    }

    /**
     * Returns summaries for every calendar day between {@code startDate} and
     * {@code endDate} (inclusive) for the given user. Unlike the current-user
     * variant this does not rely on the security context, so scheduled jobs
     * can compute summaries for any user.
     *
     * @param user      the user to compute the summaries for
     * @param startDate first day of the range (inclusive)
     * @param endDate   last day of the range (inclusive)
     * @return list of {@link DaySummaryDTO}, one per day
     */
    public List<DaySummaryDTO> getSummary(User user, LocalDate startDate, LocalDate endDate) {
        List<TimeEntryDTO> entries = timeTrackingService.getTimeEntries(user, startDate, endDate);
        List<Absence> absences = timeTrackingService.getAbsences(user, startDate, endDate);
        Map<LocalDate, List<TimeEntryDTO>> entriesByDate = entries.stream()
                .collect(Collectors.groupingBy(TimeEntryDTO::getDate));
        Map<LocalDate, Absence> absencesByDate = new HashMap<>();
        for (Absence absence : absences) {
            absencesByDate.put(absence.getDate(), absence);
        }

        Set<DayOfWeek> workingDays = user.getWorkingDaysOrDefault();
        int dailyTargetMinutes = calculateDailyTargetMinutes(
                user.getWeeklyTargetHours(), workingDays.size());

        Map<LocalDate, String> customDays = customHolidayService.getDays(user, startDate, endDate);
        Set<LocalDate> holidays = new HashSet<>(customDays.keySet());
        if (user.getCountryCode() != null) {
            holidays.addAll(loadHolidaysForRange(user.getCountryCode(),
                    user.getSubdivisionCode(), startDate, endDate));
        }

        return startDate.datesUntil(endDate.plusDays(1L))
                .map(date -> createDaySummaryDTO(
                        date,
                        entriesByDate.getOrDefault(date, List.of()),
                        absencesByDate.get(date),
                        dailyTargetMinutes,
                        workingDays,
                        holidays,
                        customDays,
                        user.getCountryCode(),
                        user.getSubdivisionCode()))
                .toList();
    }

    /**
     * Returns the aggregated progress towards the user's weekly hour target for
     * the current week (see {@link #getCurrentWeek()}).
     *
     * @return a {@link WeeklyProgressDTO} with worked minutes, target minutes,
     * percentage, and a flag indicating whether a target is configured
     */
    public WeeklyProgressDTO getWeeklyProgress() {
        return getWeeklyProgress(getCurrentWeek());
    }

    /**
     * Aggregates the progress towards the weekly hour target for an already
     * loaded week, avoiding a second query when the caller needs both.
     *
     * @param currentWeek the summaries returned by {@link #getCurrentWeek()}
     * @return a {@link WeeklyProgressDTO} with worked minutes, target minutes,
     * percentage, and a flag indicating whether a target is configured
     */
    public WeeklyProgressDTO getWeeklyProgress(List<DaySummaryDTO> currentWeek) {
        log.info("Retrieving weekly progress");
        int workedMinutes = currentWeek.stream().mapToInt(DaySummaryDTO::workedMinutes).sum();
        int targetMinutes = currentWeek.stream().mapToInt(DaySummaryDTO::targetMinutes).sum();
        int percentage = targetMinutes > 0 ? (workedMinutes * 100) / targetMinutes : 0;
        boolean hasTarget = targetMinutes > 0;
        return new WeeklyProgressDTO(workedMinutes, targetMinutes, percentage, hasTarget);
    }

    /**
     * Aggregates the weekly numbers for the weekly summary push: week
     * actual/target up to and including the evaluation day, the number of
     * expected and incomplete workdays, and the year-to-date balance.
     *
     * <p>The week starts on the country-specific first day of the week (see
     * {@link WeekStart}). Expected workdays are days with a positive daily
     * target; days with an absence or a public holiday are never counted as
     * incomplete.
     *
     * @param user  the user to compute the summary for
     * @param today the evaluation day, typically the Friday of the push
     * @return the aggregated {@link WeekSummary}
     */
    public WeekSummary getWeekSummary(User user, LocalDate today) {
        DayOfWeek firstDay = WeekStart.forCountry(user.getCountryCode());
        LocalDate weekStart = today.with(TemporalAdjusters.previousOrSame(firstDay));
        List<DaySummaryDTO> week = getSummary(user, weekStart, today);
        List<DaySummaryDTO> expectedDays = week.stream()
                .filter(day -> day.isWorkday() && day.targetMinutes() > 0)
                .toList();
        int incompleteWorkdays = (int) expectedDays.stream()
                .filter(day -> day.workedMinutes() < day.targetMinutes())
                .count();
        int yearBalanceMinutes = getSummary(user, today.with(TemporalAdjusters.firstDayOfYear()), today).stream()
                .mapToInt(DaySummaryDTO::balanceMinutes)
                .sum();
        return new WeekSummary(
                week.stream().mapToInt(DaySummaryDTO::workedMinutes).sum(),
                week.stream().mapToInt(DaySummaryDTO::targetMinutes).sum(),
                expectedDays.size(),
                incompleteWorkdays,
                yearBalanceMinutes);
    }

    /**
     * Returns the most recent configured workday before today that has neither
     * a time entry nor an absence, or {@code null} when every workday of the
     * lookback window is booked.
     *
     * <p>Today itself is never returned: an unfinished current day is not a gap
     * yet. Weekend days, public and custom holidays, and days with an absence
     * do not qualify; any time entry on a day counts as booked regardless of
     * its length.
     *
     * @return the open workday's summary, or {@code null} if none was found
     */
    public DaySummaryDTO findLastOpenWorkday() {
        User user = userService.getCurrentUser();
        LocalDate today = LocalDate.now(clock);
        LocalDate searchStart = today.minusDays(OPEN_WORKDAY_LOOKBACK_DAYS);
        LocalDate searchEnd = today.minusDays(1);

        Set<LocalDate> bookedDates = timeTrackingService.getTimeEntries(searchStart, searchEnd).stream()
                .map(TimeEntryDTO::getDate)
                .collect(Collectors.toSet());
        Set<LocalDate> absenceDates = timeTrackingService.getAbsences(searchStart, searchEnd).stream()
                .map(Absence::getDate)
                .collect(Collectors.toSet());

        Set<DayOfWeek> workingDays = user.getWorkingDaysOrDefault();
        Map<LocalDate, String> customDays = customHolidayService.getDays(user, searchStart, searchEnd);
        Set<LocalDate> holidays = new HashSet<>(customDays.keySet());
        if (user.getCountryCode() != null) {
            holidays.addAll(loadHolidaysForRange(user.getCountryCode(),
                    user.getSubdivisionCode(), searchStart, searchEnd));
        }
        int dailyTargetMinutes = calculateDailyTargetMinutes(
                user.getWeeklyTargetHours(), workingDays.size());

        for (LocalDate date = searchEnd; !date.isBefore(searchStart); date = date.minusDays(1)) {
            boolean openWorkday = workingDays.contains(date.getDayOfWeek())
                    && !holidays.contains(date)
                    && !absenceDates.contains(date)
                    && !bookedDates.contains(date);
            if (openWorkday) {
                return createDaySummaryDTO(date, List.of(), null, dailyTargetMinutes,
                        workingDays, holidays, customDays,
                        user.getCountryCode(), user.getSubdivisionCode());
            }
        }
        return null;
    }

    /**
     * Compatibility overload for tests and existing call sites that still pass
     * a single entry instead of a list.
     */
    DaySummaryDTO createDaySummaryDTO(LocalDate date,
                                      TimeEntryDTO entry,
                                      Absence absence,
                                      int dailyTargetMinutes,
                                      Set<DayOfWeek> workingDays,
                                      Set<LocalDate> holidays,
                                      String countryCode,
                                      String subdivisionCode) {
        List<TimeEntryDTO> entries = entry != null ? List.of(entry) : List.of();
        return createDaySummaryDTO(
                date,
                entries,
                absence,
                dailyTargetMinutes,
                workingDays,
                holidays,
                Map.of(),
                countryCode,
                subdivisionCode);
    }

    private DaySummaryDTO createDaySummaryDTO(LocalDate date,
                                              List<TimeEntryDTO> entries,
                                              Absence absence,
                                              int dailyTargetMinutes,
                                              Set<DayOfWeek> workingDays,
                                              Set<LocalDate> holidays,
                                              Map<LocalDate, String> customDays,
                                              String countryCode,
                                              String subdivisionCode) {

        // Public holiday only applies when no manual absence is recorded
        boolean isPublicHoliday = absence == null && holidays.contains(date);

        boolean isConfiguredWorkday = workingDays.contains(date.getDayOfWeek());
        boolean isWorkday = isConfiguredWorkday && absence == null && !isPublicHoliday;

        // Flextime days and business trips keep the daily target on regular workdays
        boolean targetApplies = isConfiguredWorkday && !holidays.contains(date)
                && (absence == null || absence.getType().keepsTarget());

        int workedMinutes = entries.stream()
                .mapToInt(this::calculateWorkedMinutes)
                .sum();
        if (targetApplies && absence != null && absence.getType().creditsTarget()) {
            workedMinutes += dailyTargetMinutes;
        }

        int targetMinutes = targetApplies ? dailyTargetMinutes : 0;
        // On non-configured workdays or public holidays, any time worked is surplus
        int balance = (isConfiguredWorkday && !isPublicHoliday)
                ? workedMinutes - targetMinutes
                : workedMinutes;

        AbsenceTypeDTO effectiveAbsenceType = absence != null
                ? AbsenceTypeDTO.of(absence.getType())
                : (isPublicHoliday ? AbsenceTypeDTO.HOLIDAY : null);

        String absenceName = getAbsenceName(
                date, isPublicHoliday, absence, customDays, countryCode, subdivisionCode);

        return new DaySummaryDTO(
                date,
                isWorkday,
                workedMinutes,
                targetMinutes,
                balance,
                effectiveAbsenceType, absenceName);
    }

    /**
     * Computes the net working time in minutes for a time entry by subtracting
     * the break duration from the gross duration.
     *
     * <p>Handles three cases:
     * <ul>
     *   <li>Entry with start and end time: computes duration and subtracts break</li>
     *   <li>Entry with only start time (incomplete): computes duration from start
     *       to now and subtracts break</li>
     *   <li>Entry without start time: returns zero (not started)</li>
     * </ul>
     *
     * <p>Negative results (e.g. when break exceeds working time) are clamped to zero.
     * Midnight-crossing durations are handled automatically.
     *
     * @param entry the time entry DTO to compute
     * @return net working time in minutes, never negative
     */
    int calculateWorkedMinutes(TimeEntryDTO entry) {
        if (entry.getEndTime() == null && entry.getStartTime() != null) {
            LocalTime now = LocalTime.now(clock);
            int minutes = Math.toIntExact(
                    Duration.between(entry.getStartTime(), now).toMinutes());
            if (entry.getBreakMinutes() != null) {
                minutes -= entry.getBreakMinutes();
            }
            return Math.max(0, minutes);
        }

        if (entry.getStartTime() == null) {
            return 0;
        }

        Duration duration = Duration.between(entry.getStartTime(), entry.getEndTime());
        int minutes = (int) duration.toMinutes();
        if (minutes < 0) {
            minutes += 1440; // midnight crossing
        }
        if (entry.getBreakMinutes() != null) {
            minutes -= entry.getBreakMinutes();
        }
        return Math.max(0, minutes);
    }

    /**
     * Converts a weekly target in hours to a daily target in minutes based on
     * the number of configured working days per week.
     *
     * @param weeklyTargetHours the weekly target in hours (0–80, at most one decimal place)
     * @param workingDaysCount  the number of working days per week (1–7)
     * @return daily target in minutes; zero when either parameter is zero
     */
    int calculateDailyTargetMinutes(BigDecimal weeklyTargetHours, int workingDaysCount) {
        if (workingDaysCount <= 0 || weeklyTargetHours == null) return 0;
        BigDecimal weeklyHours = weeklyTargetHours.max(BigDecimal.ZERO).min(BigDecimal.valueOf(80));
        int weeklyMinutes = weeklyHours.multiply(BigDecimal.valueOf(60)).setScale(0, RoundingMode.HALF_UP).intValue();
        return weeklyMinutes / workingDaysCount;
    }

    /**
     * Resolves the display name for an absence or public holiday on the given date.
     *
     * <p>Priority order:
     * <ol>
     *   <li>If a manual absence exists, returns its type name (capitalized)</li>
     *   <li>If the date is a public holiday, attempts to load the holiday name
     *       from the jollyday library</li>
     *   <li>Otherwise, returns {@code null}</li>
     * </ol>
     */

    private String getAbsenceName(LocalDate date,
                                  boolean isPublicHoliday,
                                  Absence absence,
                                  Map<LocalDate, String> customDays,
                                  String countryCode,
                                  String subdivisionCode) {
        if (absence != null) {
            return absence.getType().getLabel();
        } else if (isPublicHoliday) {
            return publicHolidayService
                    .getHoliday(date, countryCode, subdivisionCode)
                    .map(holiday -> holiday.getDescription(Messages.currentLocale()))
                    .orElseGet(() -> customDays.getOrDefault(date, Messages.get("holiday.default")));
        }
        return null;
    }

    /**
     * Loads and merges public holidays from jollyday for all calendar years
     * covered by the given date range.
     *
     * <p>For single-year ranges, delegates directly to
     * {@link PublicHolidayService#getHolidays(String, String, Year)}. For
     * multi-year ranges, loads holidays for each year separately and merges
     * them into a single immutable set.
     *
     * @param countryCode     ISO country code (case-insensitive)
     * @param subdivisionCode full ISO 3166-2 code, or {@code null}
     * @param start           first day of the range (inclusive)
     * @param end             last day of the range (inclusive)
     * @return immutable set of all public holidays in the range
     */
    private Set<LocalDate> loadHolidaysForRange(String countryCode,
                                                String subdivisionCode,
                                                LocalDate start, LocalDate end) {
        if (start.getYear() == end.getYear()) {
            return publicHolidayService.getHolidays(
                    countryCode, subdivisionCode, Year.from(start));
        }
        Set<LocalDate> merged = new HashSet<>();
        for (int year = start.getYear(); year <= end.getYear(); year++) {
            merged.addAll(publicHolidayService.getHolidays(
                    countryCode, subdivisionCode, Year.of(year)));
        }
        return Collections.unmodifiableSet(merged);
    }

    /**
     * Aggregated weekly numbers as sent by the weekly summary push.
     *
     * @param workedMinutes      summed net working time of the week so far
     * @param targetMinutes      summed target minutes of the week so far
     * @param expectedWorkdays   number of workdays with a positive daily target
     * @param incompleteWorkdays number of expected workdays worked below target
     * @param yearBalanceMinutes running balance from the first day of the year through the evaluation day
     */
    public record WeekSummary(int workedMinutes, int targetMinutes,
                              int expectedWorkdays, int incompleteWorkdays,
                              int yearBalanceMinutes) {
    }
}
