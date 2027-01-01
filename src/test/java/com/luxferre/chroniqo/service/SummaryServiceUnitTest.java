package com.luxferre.chroniqo.service;

import com.luxferre.chroniqo.dto.AbsenceTypeDTO;
import com.luxferre.chroniqo.dto.DaySummaryDTO;
import com.luxferre.chroniqo.dto.TimeEntryDTO;
import com.luxferre.chroniqo.dto.WeeklyProgressDTO;
import com.luxferre.chroniqo.model.Absence;
import com.luxferre.chroniqo.model.AbsenceType;
import com.luxferre.chroniqo.model.User;
import com.luxferre.chroniqo.service.user.UserService;
import de.focus_shift.jollyday.core.Holiday;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.context.i18n.LocaleContextHolder;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.Year;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class SummaryServiceUnitTest {

    private SummaryService summaryService;

    // Monday 2026-03-02 — not a public holiday anywhere in Germany
    private static final LocalDate WEEKDAY = LocalDate.of(2026, 3, 2);
    // Saturday 2026-03-07
    private static final LocalDate WEEKEND = LocalDate.of(2026, 3, 7);
    // New Year's Day — nationwide holiday in all German states
    private static final LocalDate NEW_YEARS_DAY = LocalDate.of(2026, 1, 1);

    private static final int DAILY_TARGET_MINUTES = 468; // 39h / 5 days * 60
    private static final Set<LocalDate> NO_HOLIDAYS = Set.of();

    @BeforeEach
    void setUp() {
        summaryService = new SummaryService(
                mock(TimeTrackingService.class),
                mock(UserService.class),
                mock(PublicHolidayService.class),
                mock(CustomHolidayService.class),
                Clock.systemDefaultZone());
    }

    // =========================================================================
    // calculateWorkedMinutes
    // =========================================================================

    @Nested
    @DisplayName("calculateWorkedMinutes")
    class CalculateWorkedMinutes {

        @Test
        void completedEntry_standardDay_returnsCorrectMinutes() {
            assertThat(summaryService.calculateWorkedMinutes(
                    entry(LocalTime.of(8, 0), LocalTime.of(17, 0), 30)))
                    .isEqualTo(510);
        }

        @Test
        void completedEntry_withBreak_subtractsBreak() {
            assertThat(summaryService.calculateWorkedMinutes(
                    entry(LocalTime.of(7, 15), LocalTime.of(17, 45), 70)))
                    .isEqualTo(560);
        }

        @Test
        void completedEntry_noBreak_returnsRawDuration() {
            assertThat(summaryService.calculateWorkedMinutes(
                    entry(LocalTime.of(9, 0), LocalTime.of(17, 0), null)))
                    .isEqualTo(480);
        }

        @Test
        void completedEntry_midnightCrossing_handledCorrectly() {
            assertThat(summaryService.calculateWorkedMinutes(
                    entry(LocalTime.of(22, 0), LocalTime.of(2, 0), 0)))
                    .isEqualTo(240);
        }

        @Test
        void startedEntry_noStartTime_returnsZero() {
            assertThat(summaryService.calculateWorkedMinutes(
                    entry(null, null, null)))
                    .isEqualTo(0);
        }

        @Test
        void startedEntry_breakLargerThanWorkedTime_returnsZeroNotNegative() {
            assertThat(summaryService.calculateWorkedMinutes(
                    entry(LocalTime.of(9, 0), LocalTime.of(9, 30), 60)))
                    .isEqualTo(0);
        }

        @Test
        void startedEntry_futureStartTime_returnsZeroNotNegative() {
            TimeEntryDTO e = new TimeEntryDTO();
            e.setDate(LocalDate.now());
            e.setStartTime(LocalTime.now().plusMinutes(30));
            assertThat(summaryService.calculateWorkedMinutes(e))
                    .isGreaterThanOrEqualTo(0);
        }
    }

    // =========================================================================
    // calculateDailyTargetMinutes
    // =========================================================================

    @Nested
    @DisplayName("calculateDailyTargetMinutes")
    class CalculateDailyTargetMinutes {

        @Test
        void fiveDayWeek_40h_returns480() {
            assertThat(summaryService.            calculateDailyTargetMinutes(BigDecimal.valueOf(40), 5)).isEqualTo(480);
        }

                    @Test
                    void decimalHours_375h_fiveDayWeek_returns450() {
                        assertThat(summaryService.calculateDailyTargetMinutes(new BigDecimal("37.5"), 5)).isEqualTo(450);
                    }

                    @Test
                    void decimalHours_375h_fourDayWeek_usesIntegerDivision() {
                        // 2250 min / 4 days = 562.5 -> 562
                        assertThat(summaryService.calculateDailyTargetMinutes(new BigDecimal("37.5"), 4)).isEqualTo(562);
                    }

        @Test
        void fourDayWeek_40h_returns600() {
            assertThat(summaryService.calculateDailyTargetMinutes(BigDecimal.valueOf(40), 4)).isEqualTo(600);
        }

        @Test
        void threeDayWeek_39h_returns780() {
            assertThat(summaryService.calculateDailyTargetMinutes(BigDecimal.valueOf(39), 3)).isEqualTo(780);
        }

        @Test
        void zeroHours_returnsZero() {
            assertThat(summaryService.calculateDailyTargetMinutes(BigDecimal.ZERO, 5)).isZero();
        }

        @Test
        void zeroDays_returnsZero() {
            assertThat(summaryService.calculateDailyTargetMinutes(BigDecimal.valueOf(40), 0)).isZero();
        }

        @Test
        void negativeHours_clampedToZero() {
            assertThat(summaryService.calculateDailyTargetMinutes(BigDecimal.valueOf(-10), 5)).isZero();
        }

        @Test
        void hoursAboveMax_clampedToEighty() {
            // 80h / 5 days = 960 min/day
            assertThat(summaryService.calculateDailyTargetMinutes(BigDecimal.valueOf(999), 5)).isEqualTo(960);
        }
    }

    // =========================================================================
    // createDaySummaryDTO — standard workday / weekend logic
    // =========================================================================

    @Nested
    @DisplayName("createDaySummaryDTO — standard workday/weekend")
    class CreateDaySummaryDTO {

        @Test
        void weekday_withCompletedEntry_correctBalanceAndTarget() {
            TimeEntryDTO e = entry(WEEKDAY, LocalTime.of(7, 15), LocalTime.of(17, 45), 70);

            DaySummaryDTO result = summaryService.createDaySummaryDTO(
                    WEEKDAY, e, null,
                    DAILY_TARGET_MINUTES, User.DEFAULT_WORKING_DAYS, NO_HOLIDAYS,
                    null, null);

            assertThat(result.date()).isEqualTo(WEEKDAY);
            assertThat(result.isWorkday()).isTrue();
            assertThat(result.workedMinutes()).isEqualTo(560);
            assertThat(result.targetMinutes()).isEqualTo(DAILY_TARGET_MINUTES);
            assertThat(result.balanceMinutes()).isEqualTo(560 - DAILY_TARGET_MINUTES);
            assertThat(result.absenceType()).isNull();
        }

        @Test
        void weekday_withNoEntry_balanceIsNegativeTarget() {
            DaySummaryDTO result = summaryService.createDaySummaryDTO(
                    WEEKDAY, null, null,
                    DAILY_TARGET_MINUTES, User.DEFAULT_WORKING_DAYS, NO_HOLIDAYS,
                    null, null);

            assertThat(result.isWorkday()).isTrue();
            assertThat(result.workedMinutes()).isZero();
            assertThat(result.targetMinutes()).isEqualTo(DAILY_TARGET_MINUTES);
            assertThat(result.balanceMinutes()).isEqualTo(-DAILY_TARGET_MINUTES);
        }

        @Test
        void weekend_withEntry_balanceEqualsWorkedMinutes_noTarget() {
            TimeEntryDTO e = entry(WEEKEND, LocalTime.of(10, 0), LocalTime.of(14, 0), 0);

            DaySummaryDTO result = summaryService.createDaySummaryDTO(
                    WEEKEND, e, null,
                    DAILY_TARGET_MINUTES, User.DEFAULT_WORKING_DAYS, NO_HOLIDAYS,
                    null, null);

            assertThat(result.isWorkday()).isFalse();
            assertThat(result.workedMinutes()).isEqualTo(240);
            assertThat(result.targetMinutes()).isZero();
            assertThat(result.balanceMinutes()).isEqualTo(240);
        }

        @Test
        void weekend_withNoEntry_zeroEverything() {
            DaySummaryDTO result = summaryService.createDaySummaryDTO(
                    WEEKEND, null, null,
                    DAILY_TARGET_MINUTES, User.DEFAULT_WORKING_DAYS, NO_HOLIDAYS,
                    null, null);

            assertThat(result.workedMinutes()).isZero();
            assertThat(result.targetMinutes()).isZero();
            assertThat(result.balanceMinutes()).isZero();
        }

        @ParameterizedTest
        @EnumSource(value = AbsenceType.class, names = {"VACATION", "SICK", "PARENTAL_LEAVE", "SPECIAL_LEAVE"})
        void weekday_withAbsence_considerWorkedMinutes_absenceTypeSet(AbsenceType type) {
            TimeEntryDTO e = entry(WEEKDAY, LocalTime.of(9, 0), LocalTime.of(17, 0), 0);
            Absence a = absence(WEEKDAY, type);

            DaySummaryDTO result = summaryService.createDaySummaryDTO(
                    WEEKDAY, e, a,
                    DAILY_TARGET_MINUTES, User.DEFAULT_WORKING_DAYS, NO_HOLIDAYS,
                    null, null);

            assertThat(result.workedMinutes()).isEqualTo(480);
            assertThat(result.targetMinutes()).isZero();
            assertThat(result.balanceMinutes()).isEqualTo(480);
            assertThat(result.absenceType()).isEqualTo(AbsenceTypeDTO.of(type));
        }

        @Test
        void flexDay_keepsTarget_balanceDropsByDailyTarget() {
            DaySummaryDTO result = summaryService.createDaySummaryDTO(
                    WEEKDAY, null, absence(WEEKDAY, AbsenceType.FLEX_DAY),
                    DAILY_TARGET_MINUTES, User.DEFAULT_WORKING_DAYS, NO_HOLIDAYS,
                    null, null);

            assertThat(result.workedMinutes()).isZero();
            assertThat(result.targetMinutes()).isEqualTo(DAILY_TARGET_MINUTES);
            assertThat(result.balanceMinutes()).isEqualTo(-DAILY_TARGET_MINUTES);
            assertThat(result.absenceType()).isEqualTo(AbsenceTypeDTO.FLEX_DAY);
            assertThat(result.absenceLabel()).isEqualTo("Flextime day");
        }

        @Test
        void businessTrip_creditsTargetAsWorked_balanceNeutral() {
            DaySummaryDTO result = summaryService.createDaySummaryDTO(
                    WEEKDAY, null, absence(WEEKDAY, AbsenceType.BUSINESS_TRIP),
                    DAILY_TARGET_MINUTES, User.DEFAULT_WORKING_DAYS, NO_HOLIDAYS,
                    null, null);

            assertThat(result.workedMinutes()).isEqualTo(DAILY_TARGET_MINUTES);
            assertThat(result.targetMinutes()).isEqualTo(DAILY_TARGET_MINUTES);
            assertThat(result.balanceMinutes()).isZero();
        }

        @ParameterizedTest
        @EnumSource(value = AbsenceType.class, names = {"FLEX_DAY", "BUSINESS_TRIP"})
        void targetKeepingAbsence_onNonWorkingDay_hasNoTarget(AbsenceType type) {
            DaySummaryDTO result = summaryService.createDaySummaryDTO(
                    WEEKEND, null, absence(WEEKEND, type),
                    DAILY_TARGET_MINUTES, User.DEFAULT_WORKING_DAYS, NO_HOLIDAYS,
                    null, null);

            assertThat(result.workedMinutes()).isZero();
            assertThat(result.targetMinutes()).isZero();
            assertThat(result.balanceMinutes()).isZero();
        }

        @Test
        void nullEntry_resultsInZeroWorkedMinutes() {
            DaySummaryDTO result = summaryService.createDaySummaryDTO(
                    WEEKDAY, null, null,
                    DAILY_TARGET_MINUTES, User.DEFAULT_WORKING_DAYS, NO_HOLIDAYS,
                    null, null);

            assertThat(result.workedMinutes()).isZero();
        }
    }

    // =========================================================================
    // createDaySummaryDTO — configurable working days
    // =========================================================================

    @Nested
    @DisplayName("createDaySummaryDTO — configurable working days")
    class ConfigurableWorkingDays {

        @Test
        void saturdayIsWorkday_inSixDayWeek_hasTarget() {
            LocalDate saturday = LocalDate.now()
                    .with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY));
            Set<DayOfWeek> sixDayWeek = EnumSet.of(
                    DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                    DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY);

            DaySummaryDTO result = summaryService.createDaySummaryDTO(
                    saturday, null, null, 480, sixDayWeek, NO_HOLIDAYS,
                    null, null);

            assertThat(result.isWorkday()).isTrue();
            assertThat(result.targetMinutes()).isEqualTo(480);
            assertThat(result.balanceMinutes()).isEqualTo(-480);
        }

        @Test
        void mondayIsNotWorkday_inFourDayWeek_noTarget() {
            LocalDate monday = LocalDate.now()
                    .with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));
            Set<DayOfWeek> tueThuFri = EnumSet.of(
                    DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                    DayOfWeek.THURSDAY, DayOfWeek.FRIDAY);

            DaySummaryDTO result = summaryService.createDaySummaryDTO(
                    monday, null, null, 480, tueThuFri, NO_HOLIDAYS,
                    null, null);

            assertThat(result.isWorkday()).isFalse();
            assertThat(result.targetMinutes()).isZero();
        }

        @Test
        void mondayIsNotWorkday_workedAnywayOnMonday_countsAsSurplus() {
            LocalDate monday = LocalDate.now()
                    .with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));
            Set<DayOfWeek> tueThuFri = EnumSet.of(
                    DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                    DayOfWeek.THURSDAY, DayOfWeek.FRIDAY);
            TimeEntryDTO e = entry(monday, LocalTime.of(9, 0), LocalTime.of(13, 0), 0);

            DaySummaryDTO result = summaryService.createDaySummaryDTO(
                    monday, e, null, 480, tueThuFri, NO_HOLIDAYS,
                    null, null);

            assertThat(result.isWorkday()).isFalse();
            assertThat(result.targetMinutes()).isZero();
            assertThat(result.workedMinutes()).isEqualTo(240);
            assertThat(result.balanceMinutes()).isEqualTo(240); // surplus
        }
    }

    // =========================================================================
    // createDaySummaryDTO — public holidays
    // =========================================================================

    @Nested
    @DisplayName("createDaySummaryDTO — public holidays")
    class PublicHolidays {

        private SummaryService spySummaryService;

        @BeforeEach
        void setUp() {
            UserService mockUs = mock(UserService.class);
            User user = new User();
            user.setCountryCode("DE");
            user.setSubdivisionCode("DE-BY");
            when(mockUs.getCurrentUser()).thenReturn(user);

            spySummaryService = new SummaryService(
                    mock(TimeTrackingService.class), mockUs, mock(PublicHolidayService.class),
                    mock(CustomHolidayService.class),
                    Clock.systemDefaultZone());
        }

        @Test
        void publicHoliday_noEntry_isNotWorkday_absenceTypeHoliday() {
            DaySummaryDTO result = spySummaryService.createDaySummaryDTO(
                    NEW_YEARS_DAY, null, null,
                    DAILY_TARGET_MINUTES, User.DEFAULT_WORKING_DAYS,
                    Set.of(NEW_YEARS_DAY), "DE", "DE-BY");

            assertThat(result.isWorkday()).isFalse();
            assertThat(result.targetMinutes()).isZero();
            assertThat(result.workedMinutes()).isZero();
            assertThat(result.balanceMinutes()).isZero();
            assertThat(result.absenceType()).isEqualTo(AbsenceTypeDTO.HOLIDAY);
        }

        @Test
        void publicHoliday_workedOnThatDay_considerWorkedMinutes_holidayBadge() {
            TimeEntryDTO e = entry(NEW_YEARS_DAY,
                    LocalTime.of(9, 0), LocalTime.of(13, 0), 0);

            DaySummaryDTO result = spySummaryService.createDaySummaryDTO(
                    NEW_YEARS_DAY, e, null,
                    DAILY_TARGET_MINUTES, User.DEFAULT_WORKING_DAYS,
                    Set.of(NEW_YEARS_DAY), "DE", "DE-BY");

            assertThat(result.isWorkday()).isFalse();
            assertThat(result.targetMinutes()).isZero();
            assertThat(result.workedMinutes()).isEqualTo(240);
            assertThat(result.absenceType()).isEqualTo(AbsenceTypeDTO.HOLIDAY);
        }

        @Test
        void manualAbsence_overridesPublicHoliday() {
            Absence vacation = absence(NEW_YEARS_DAY, AbsenceType.VACATION);

            DaySummaryDTO result = spySummaryService.createDaySummaryDTO(
                    NEW_YEARS_DAY, null, vacation,
                    DAILY_TARGET_MINUTES, User.DEFAULT_WORKING_DAYS,
                    Set.of(NEW_YEARS_DAY), "DE", "DE-BY");

            assertThat(result.absenceType()).isEqualTo(AbsenceTypeDTO.VACATION);
        }

        @Test
        void regularWorkday_notInHolidaySet_notAffected() {
            DaySummaryDTO result = spySummaryService.createDaySummaryDTO(
                    WEEKDAY, null, null,
                    DAILY_TARGET_MINUTES, User.DEFAULT_WORKING_DAYS,
                    Set.of(NEW_YEARS_DAY), "DE", "DE-BY"); // holiday is a different date

            assertThat(result.isWorkday()).isTrue();
            assertThat(result.absenceType()).isNull();
        }

        @Test
        void emptyHolidaySet_noEffect() {
            // When no country is configured the holiday set is empty;
            // New Year's Day is then treated as a normal working day
            DaySummaryDTO result = spySummaryService.createDaySummaryDTO(
                    NEW_YEARS_DAY, null, null,
                    DAILY_TARGET_MINUTES, User.DEFAULT_WORKING_DAYS,
                    NO_HOLIDAYS, "DE", "DE-BY");

            assertThat(result.isWorkday()).isTrue();
            assertThat(result.absenceType()).isNull();
        }
    }

    // =========================================================================
    // PublicHolidayService — live jollyday (no mocking)
    // =========================================================================

    @Nested
    @DisplayName("PublicHolidayService — live jollyday integration")
    class PublicHolidayServiceIntegration {

        private PublicHolidayService holidayService;

        @BeforeEach
        void setUp() {
            CountrySubdivisionRegistry registry = new CountrySubdivisionRegistry();
            registry.init();
            holidayService = new PublicHolidayService(registry);
        }

        @Test
        void newYearsDay2026_isHolidayInGermany() {
            assertThat(holidayService.isHoliday(
                    LocalDate.of(2026, 1, 1), "DE", null)).isTrue();
        }

        @Test
        void christmasDay2026_isHolidayInGermany() {
            assertThat(holidayService.isHoliday(
                    LocalDate.of(2026, 12, 25), "DE", null)).isTrue();
        }

        @Test
        void epiphany2026_isHolidayInBavaria_notInBerlin() {
            // 6 Jan — only BY, BW, ST in Germany
            assertThat(holidayService.isHoliday(
                    LocalDate.of(2026, 1, 6), "DE", "DE-BY")).isTrue();
            assertThat(holidayService.isHoliday(
                    LocalDate.of(2026, 1, 6), "DE", "DE-BE")).isFalse();
        }

        @Test
        void fronleichnam2026_isHolidayInNRW_notInHamburg() {
            // Corpus Christi 2026 = 4 June
            assertThat(holidayService.isHoliday(
                    LocalDate.of(2026, 6, 4), "DE", "DE-NW")).isTrue();
            assertThat(holidayService.isHoliday(
                    LocalDate.of(2026, 6, 4), "DE", "DE-HH")).isFalse();
        }

        @Test
        void regularWorkday_isNotHoliday() {
            // 2026-03-02 (Monday) — no holiday anywhere in Germany
            assertThat(holidayService.isHoliday(WEEKDAY, "DE", "DE-BY")).isFalse();
        }

        @Test
        void unsupportedCountry_returnsEmptySet() {
            // A country code that jollyday has no calendar for
            Set<LocalDate> result = holidayService.getHolidays("XX", null, Year.of(2026));
            assertThat(result).isEmpty();
        }

        @Test
        void unsupportedCountry_new_returnsEmptySet() {
            // A country code that jollyday has no calendar for
            Set<Holiday> result = holidayService.getHolidaysNew("XX", null, Year.of(2026));
            assertThat(result).isEmpty();
        }

        @Test
        void nullCountry_returnsEmptySet() {
            assertThat(holidayService.getHolidays(null, null, Year.of(2026))).isEmpty();
        }

        @Test
        void nullCountry_new_returnsEmptySet() {
            assertThat(holidayService.getHolidaysNew(null, null, Year.of(2026))).isEmpty();
        }

        @Test
        void results_areNotCached_sameInstanceReturned() {
            Set<LocalDate> first = holidayService.getHolidays("DE", null, Year.of(2026));
            Set<LocalDate> second = holidayService.getHolidays("DE", null, Year.of(2026));
            assertThat(first).isNotSameAs(second);
        }

        @Test
        void results_areCached_sameInstanceReturned() {
            Set<Holiday> first = holidayService.getHolidaysNew("DE", null, Year.of(2026));
            Set<Holiday> second = holidayService.getHolidaysNew("DE", null, Year.of(2026));
            assertThat(first).isSameAs(second);
        }

        @Test
        void newYearsDay_isHolidayInAustria() {
            assertThat(holidayService.isHoliday(
                    LocalDate.of(2026, 1, 1), "AT", null)).isTrue();
        }
    }

    // =========================================================================
    // CountrySubdivisionRegistry
    // =========================================================================

    @Nested
    @DisplayName("CountrySubdivisionRegistry")
    class CountrySubdivisionRegistryTests {

        private CountrySubdivisionRegistry registry;

        @BeforeEach
        void setUp() {
            registry = new CountrySubdivisionRegistry();
            registry.init();
        }

        @Test
        void allCountries_containsGermany() {
            assertThat(registry.getAllCountries()).containsKey("DE");
            assertThat(registry.getAllCountries().get("DE")).isEqualTo("Germany");
        }

        @Test
        void allCountries_isSortedAlphabetically() {
            List<String> names = new java.util.ArrayList<>(
                    registry.getAllCountries().values());
            List<String> sorted = names.stream().sorted().toList();
            assertThat(names).isEqualTo(sorted);
        }

        @Test
        void germanySubdivisions_containsBavaria() {
            Map<String, String> subs = registry.getSubdivisions("DE");
            assertThat(subs).containsKey("DE-BY");
            assertThat(subs.get("DE-BY")).isEqualTo("Bayern");
        }

        @Test
        void subdivisions_caseInsensitive() {
            assertThat(registry.getSubdivisions("de"))
                    .isEqualTo(registry.getSubdivisions("DE"));
        }

        @Test
        void hasHolidaySupport_germany_true() {
            assertThat(registry.hasHolidaySupport("DE")).isTrue();
        }

        @Test
        void hasHolidaySupport_unknownCode_false() {
            assertThat(registry.hasHolidaySupport("XX")).isFalse();
        }

        @Test
        void toJollyDaySubdivision_extractsSuffix() {
            assertThat(registry.toJollyDaySubdivision("DE-BY")).isEqualTo("BY");
            assertThat(registry.toJollyDaySubdivision("GB-ENG")).isEqualTo("ENG");
            assertThat(registry.toJollyDaySubdivision("BY")).isEqualTo("BY");
        }
    }

    // =========================================================================
    // getWeeklyProgress
    // =========================================================================

    @Nested
    @DisplayName("getWeeklyProgress")
    class GetWeeklyProgress {

        private SummaryService spySummaryService;

        @BeforeEach
        void setUp() {
            TimeTrackingService mockTts = mock(TimeTrackingService.class);
            UserService mockUs = mock(UserService.class);
            PublicHolidayService mockPhs = mock(PublicHolidayService.class);

            spySummaryService = new SummaryService(
                    mockTts, mockUs, mockPhs,
                    mock(CustomHolidayService.class),
                    Clock.systemDefaultZone());

            User user = new User();
            user.setWeeklyTargetHours(BigDecimal.valueOf(39));
            when(mockUs.getCurrentUser()).thenReturn(user);
            when(mockTts.getTimeEntries(any(), any())).thenReturn(Collections.emptyList());
            when(mockTts.getAbsences(any(), any())).thenReturn(Collections.emptyList());
            when(mockPhs.getHolidays(any(), any(), any(Year.class)))
                    .thenReturn(Set.of());

            LocaleContextHolder.setLocale(Locale.GERMANY);
        }

        @AfterEach
        void tearDown() {
            LocaleContextHolder.resetLocaleContext();
        }

        @Test
        void normalWeek_hasTargetTrue_percentageZeroWithNoEntries() {
            WeeklyProgressDTO result = spySummaryService.getWeeklyProgress();
            assertThat(result.hasTarget()).isTrue();
            assertThat(result.targetMinutes()).isGreaterThan(0);
            assertThat(result.percentage()).isEqualTo(0);
        }

        @Test
        void weeklyProgressDTO_noTarget_hasTargetFalse() {
            WeeklyProgressDTO noTarget = new WeeklyProgressDTO(0, 0, 0, false);
            assertThat(noTarget.hasTarget()).isFalse();
        }

        @Test
        void weeklyProgressDTO_over100Percent_notCappedInDTO() {
            WeeklyProgressDTO over100 = new WeeklyProgressDTO(600, 468, 128, true);
            assertThat(over100.percentage()).isEqualTo(128);
        }
    }

    // =========================================================================
    // findLastOpenWorkday
    // =========================================================================

    @Nested
    @DisplayName("findLastOpenWorkday")
    class FindLastOpenWorkday {

        private static final LocalDate TODAY = LocalDate.of(2026, 3, 11); // Wednesday
        private static final LocalDate YESTERDAY = LocalDate.of(2026, 3, 10);
        private static final LocalDate MONDAY = LocalDate.of(2026, 3, 9);
        private static final LocalDate LAST_FRIDAY = LocalDate.of(2026, 3, 6);
        private static final LocalDate BEFORE_WINDOW = LocalDate.of(2026, 2, 24);

        private TimeTrackingService tts;
        private PublicHolidayService phs;
        private CustomHolidayService chs;
        private User user;

        @BeforeEach
        void setUp() {
            tts = mock(TimeTrackingService.class);
            phs = mock(PublicHolidayService.class);
            chs = mock(CustomHolidayService.class);

            user = new User();
            user.setWeeklyTargetHours(BigDecimal.valueOf(39));
            UserService us = mock(UserService.class);
            when(us.getCurrentUser()).thenReturn(user);

            Clock clock = Clock.fixed(
                    TODAY.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant(),
                    ZoneId.systemDefault());
            summaryService = new SummaryService(tts, us, phs, chs, clock);

            when(tts.getTimeEntries(any(), any())).thenReturn(Collections.emptyList());
            when(tts.getAbsences(any(), any())).thenReturn(Collections.emptyList());
            when(chs.getDays(any(), any(), any())).thenReturn(Map.of());
        }

        @Test
        void openWorkdayBeforeToday_returnsThatDay() {
            DaySummaryDTO result = summaryService.findLastOpenWorkday();

            assertThat(result).isNotNull();
            assertThat(result.date()).isEqualTo(YESTERDAY);
            assertThat(result.isWorkday()).isTrue();
            assertThat(result.workedMinutes()).isZero();
            assertThat(result.targetMinutes()).isEqualTo(468);
            assertThat(result.balanceMinutes()).isEqualTo(-468);
            assertThat(result.absenceType()).isNull();
        }

        @Test
        void searchesFromYesterdayBackToWindowStart() {
            summaryService.findLastOpenWorkday();

            verify(tts).getTimeEntries(eq(TODAY.minusDays(14)), eq(YESTERDAY));
            verify(tts).getAbsences(eq(TODAY.minusDays(14)), eq(YESTERDAY));
        }

        @Test
        void mostRecentDayBooked_returnsOlderOpenWorkday() {
            when(tts.getTimeEntries(any(), any()))
                    .thenReturn(List.of(entry(YESTERDAY, LocalTime.of(9, 0), LocalTime.of(17, 0), 0)));

            DaySummaryDTO result = summaryService.findLastOpenWorkday();

            assertThat(result).isNotNull();
            assertThat(result.date()).isEqualTo(MONDAY);
        }

        @Test
        void weekendDaysSkipped_returnsLastWorkday() {
            when(tts.getTimeEntries(any(), any())).thenReturn(List.of(
                    entry(MONDAY, LocalTime.of(9, 0), LocalTime.of(17, 0), 0),
                    entry(YESTERDAY, LocalTime.of(9, 0), LocalTime.of(17, 0), 0)));

            DaySummaryDTO result = summaryService.findLastOpenWorkday();

            assertThat(result).isNotNull();
            assertThat(result.date()).isEqualTo(LAST_FRIDAY);
        }

        @Test
        void absenceOnMostRecentWorkday_skipped_returnsOlderOpenWorkday() {
            when(tts.getAbsences(any(), any())).thenReturn(List.of(absence(YESTERDAY, AbsenceType.VACATION)));
            when(tts.getTimeEntries(any(), any()))
                    .thenReturn(List.of(entry(MONDAY, LocalTime.of(9, 0), LocalTime.of(17, 0), 0)));

            DaySummaryDTO result = summaryService.findLastOpenWorkday();

            assertThat(result).isNotNull();
            assertThat(result.date()).isEqualTo(LAST_FRIDAY);
        }

        @Test
        void publicHoliday_skipped() {
            user.setCountryCode("DE");
            when(phs.getHolidays(any(), any(), any(Year.class))).thenReturn(Set.of(YESTERDAY));

            DaySummaryDTO result = summaryService.findLastOpenWorkday();

            assertThat(result).isNotNull();
            assertThat(result.date()).isEqualTo(MONDAY);
        }

        @Test
        void customHoliday_skipped() {
            when(chs.getDays(any(), any(), any())).thenReturn(Map.of(YESTERDAY, "Company outing"));

            DaySummaryDTO result = summaryService.findLastOpenWorkday();

            assertThat(result).isNotNull();
            assertThat(result.date()).isEqualTo(MONDAY);
        }

        @Test
        void zeroMinuteEntry_countsAsBooked() {
            when(tts.getTimeEntries(any(), any()))
                    .thenReturn(List.of(entry(YESTERDAY, LocalTime.of(9, 0), LocalTime.of(9, 0), 0)));

            DaySummaryDTO result = summaryService.findLastOpenWorkday();

            assertThat(result).isNotNull();
            assertThat(result.date()).isEqualTo(MONDAY);
        }

        @Test
        void noOpenWorkdayWithinLookback_returnsNull() {
            when(tts.getTimeEntries(any(), any()))
                    .thenReturn(allWindowWorkdays().stream().map(this::bookedEntry).toList());

            assertThat(summaryService.findLastOpenWorkday()).isNull();
        }

        @Test
        void openWorkdayBeyondLookback_ignored() {
            // Everything inside the window is booked, but BEFORE_WINDOW (just outside
            // it) stays open — the gap detection must not reach that far back.
            List<TimeEntryDTO> entries = new ArrayList<>(allWindowWorkdays().stream()
                    .map(this::bookedEntry)
                    .toList());
            entries.add(entry(BEFORE_WINDOW, LocalTime.of(9, 0), LocalTime.of(17, 0), 0));
            when(tts.getTimeEntries(any(), any())).thenReturn(entries);

            assertThat(summaryService.findLastOpenWorkday()).isNull();
        }

        private List<LocalDate> allWindowWorkdays() {
            return TODAY.minusDays(14).datesUntil(TODAY)
                    .filter(d -> User.DEFAULT_WORKING_DAYS.contains(d.getDayOfWeek()))
                    .toList();
        }

        private TimeEntryDTO bookedEntry(LocalDate date) {
            return entry(date, LocalTime.of(9, 0), LocalTime.of(17, 0), 0);
        }
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private TimeEntryDTO entry(LocalTime start, LocalTime end, Integer breakMin) {
        return entry(WEEKDAY, start, end, breakMin);
    }

    private TimeEntryDTO entry(LocalDate date, LocalTime start, LocalTime end,
                               Integer breakMin) {
        TimeEntryDTO dto = new TimeEntryDTO();
        dto.setDate(date);
        dto.setStartTime(start);
        dto.setEndTime(end);
        dto.setBreakMinutes(breakMin);
        return dto;
    }

    private Absence absence(LocalDate date, AbsenceType type) {
        Absence a = new Absence();
        a.setDate(date);
        a.setType(type);
        return a;
    }

    // =========================================================================
    // getToday - retrieve today's summary
    // =========================================================================

    @Nested
    @DisplayName("getToday")
    class GetToday {

        private SummaryService spySummaryService;
        private Clock fixedClock;

        @BeforeEach
        void setUp() {
            TimeTrackingService mockTts = mock(TimeTrackingService.class);
            UserService mockUs = mock(UserService.class);
            PublicHolidayService mockPhs = mock(PublicHolidayService.class);

            fixedClock = Clock.fixed(Instant.now(), ZoneId.systemDefault());

            spySummaryService = new SummaryService(
                    mockTts, mockUs, mockPhs,
                    mock(CustomHolidayService.class),
                    fixedClock);

            User user = new User();
            user.setWeeklyTargetHours(BigDecimal.valueOf(39));
            when(mockUs.getCurrentUser()).thenReturn(user);
            when(mockTts.getTimeEntries(any(), any())).thenReturn(Collections.emptyList());
            when(mockTts.getAbsences(any(), any())).thenReturn(Collections.emptyList());
            when(mockPhs.getHolidays(any(), any(), any(Year.class))).thenReturn(Set.of());

            LocaleContextHolder.setLocale(Locale.GERMANY);
        }

        @AfterEach
        void tearDown() {
            LocaleContextHolder.resetLocaleContext();
        }

        @Test
        void getToday_returnsCurrentDateSummary() {
            DaySummaryDTO result = spySummaryService.getToday();

            assertThat(result).isNotNull();
            assertThat(result.date()).isEqualTo(LocalDate.now(fixedClock));
        }

        @Test
        void getToday_whenNoEntries_createsEmptyDaySummary() {
            DaySummaryDTO result = spySummaryService.getToday();

            assertThat(result).isNotNull();
            assertThat(result.workedMinutes()).isZero();
        }
    }

    // =========================================================================
    // getCurrentWeek - retrieve week summaries
    // =========================================================================

    @Nested
    @DisplayName("getCurrentBalance")
    class GetCurrentBalance {

        private TimeTrackingService mockTts;
        private UserService mockUs;
        private PublicHolidayService mockPhs;
        private SummaryService sut;
        private Clock fixedClock;
        private User user;

        @BeforeEach
        void setUp() {
            mockTts = mock(TimeTrackingService.class);
            mockUs = mock(UserService.class);
            mockPhs = mock(PublicHolidayService.class);

            fixedClock = Clock.fixed(Instant.now(), ZoneId.systemDefault());

            sut = new SummaryService(
                    mockTts,
                    mockUs,
                    mockPhs,
                    mock(CustomHolidayService.class),
                    fixedClock);

            user = new User();
            user.setWeeklyTargetHours(BigDecimal.valueOf(40));
            when(mockUs.getCurrentUser()).thenReturn(user);
            when(mockTts.getTimeEntries(same(user), any(), any())).thenReturn(Collections.emptyList());
            when(mockTts.getAbsences(same(user), any(), any())).thenReturn(Collections.emptyList());
            when(mockPhs.getHolidays(any(), any(), any(Year.class))).thenReturn(Set.of());
        }

        @Test
        void usesYearStartToTodayRange() {
            LocalDate today = LocalDate.now(fixedClock);
            LocalDate yearStart = today.with(TemporalAdjusters.firstDayOfYear());

            sut.getCurrentBalance();

            verify(mockTts).getTimeEntries(same(user), eq(yearStart), eq(today));
            verify(mockTts).getAbsences(same(user), eq(yearStart), eq(today));
        }

        @Test
        void delegatesToRangeSummaryAggregation() {
            LocalDate today = LocalDate.now(fixedClock);
            LocalDate yearStart = today.with(TemporalAdjusters.firstDayOfYear());

            int expected = sut.getSummary(yearStart, today).stream()
                    .mapToInt(DaySummaryDTO::balanceMinutes)
                    .sum();

            int actual = sut.getCurrentBalance();

            assertThat(actual).isEqualTo(expected);
        }

        @Test
        void getSummary_holidayRange_resolvesCurrentUserOnlyOnce() {
            LocalDate startDate = LocalDate.now(fixedClock).with(TemporalAdjusters.firstDayOfYear());
            LocalDate endDate = startDate.plusDays(2);
            when(mockPhs.getHolidays(any(), any(), any(Year.class)))
                    .thenReturn(Set.of(startDate));
            when(mockPhs.getHoliday(eq(startDate), any(), any()))
                    .thenReturn(Optional.empty());

            sut.getSummary(startDate, endDate);

            verify(mockUs, times(1)).getCurrentUser();
        }
    }

    @Nested
    @DisplayName("getCurrentWeek")
    class GetCurrentWeek {

        private SummaryService spySummaryService;
        private User user;

        @BeforeEach
        void setUp() {
            TimeTrackingService mockTts = mock(TimeTrackingService.class);
            UserService mockUs = mock(UserService.class);
            PublicHolidayService mockPhs = mock(PublicHolidayService.class);

            spySummaryService = new SummaryService(
                    mockTts, mockUs, mockPhs,
                    mock(CustomHolidayService.class),
                    Clock.systemDefaultZone());

            user = new User();
            user.setWeeklyTargetHours(BigDecimal.valueOf(39));
            when(mockUs.getCurrentUser()).thenReturn(user);
            when(mockTts.getTimeEntries(any(), any())).thenReturn(Collections.emptyList());
            when(mockTts.getAbsences(any(), any())).thenReturn(Collections.emptyList());
            when(mockPhs.getHolidays(any(), any(), any(Year.class))).thenReturn(Set.of());
        }

        @Test
        void getCurrentWeek_returnsSevenDaySummaries() {
            List<DaySummaryDTO> result = spySummaryService.getCurrentWeek();

            assertThat(result).hasSize(7);
        }

        @Test
        void getCurrentWeek_startsOnMondayWithoutCountry() {
            List<DaySummaryDTO> result = spySummaryService.getCurrentWeek();

            assertThat(result.getFirst().date().getDayOfWeek()).isEqualTo(DayOfWeek.MONDAY);
            assertThat(result.getLast().date().getDayOfWeek()).isEqualTo(DayOfWeek.SUNDAY);
        }

        @Test
        void getCurrentWeek_startsOnSundayForUsUsers() {
            user.setCountryCode("US");

            List<DaySummaryDTO> result = spySummaryService.getCurrentWeek();

            assertThat(result).hasSize(7);
            assertThat(result.getFirst().date().getDayOfWeek()).isEqualTo(DayOfWeek.SUNDAY);
            assertThat(result.getLast().date().getDayOfWeek()).isEqualTo(DayOfWeek.SATURDAY);
        }

        @Test
        void getCurrentWeek_containsToday() {
            LocalDate today = LocalDate.now();

            List<DaySummaryDTO> result = spySummaryService.getCurrentWeek();

            assertThat(result).extracting(DaySummaryDTO::date).contains(today);
        }
    }

    // =========================================================================
    // getSummary with year parameter
    // =========================================================================

    @Nested
    @DisplayName("getSummary(year)")
    class GetSummaryByYear {

        private SummaryService spySummaryService;

        @BeforeEach
        void setUp() {
            TimeTrackingService mockTts = mock(TimeTrackingService.class);
            UserService mockUs = mock(UserService.class);
            PublicHolidayService mockPhs = mock(PublicHolidayService.class);

            spySummaryService = new SummaryService(
                    mockTts, mockUs, mockPhs,
                    mock(CustomHolidayService.class),
                    Clock.systemDefaultZone());

            User user = new User();
            user.setWeeklyTargetHours(BigDecimal.valueOf(39));
            when(mockUs.getCurrentUser()).thenReturn(user);
            when(mockTts.getTimeEntries(any(), any())).thenReturn(Collections.emptyList());
            when(mockTts.getAbsences(any(), any())).thenReturn(Collections.emptyList());
            when(mockPhs.getHolidays(any(), any(), any(Year.class))).thenReturn(Set.of());

            LocaleContextHolder.setLocale(Locale.GERMANY);
        }

        @AfterEach
        void tearDown() {
            LocaleContextHolder.resetLocaleContext();
        }

        @Test
        void getSummaryYear_returns365DaySummaries() {
            List<DaySummaryDTO> result = spySummaryService.getSummary(2026);

            assertThat(result).hasSize(365);
        }

        @Test
        void getSummaryYear_leapYear_returns366DaySummaries() {
            List<DaySummaryDTO> result = spySummaryService.getSummary(2024); // leap year

            assertThat(result).hasSize(366);
        }

        @Test
        void getSummaryYear_allDatesInYear() {
            List<DaySummaryDTO> result = spySummaryService.getSummary(2026);

            LocalDate yearStart = LocalDate.of(2026, 1, 1);
            LocalDate yearEnd = LocalDate.of(2026, 12, 31);

            for (DaySummaryDTO summary : result) {
                assertThat(summary.date()).isAfterOrEqualTo(yearStart);
                assertThat(summary.date()).isBeforeOrEqualTo(yearEnd);
            }
        }
    }
}
