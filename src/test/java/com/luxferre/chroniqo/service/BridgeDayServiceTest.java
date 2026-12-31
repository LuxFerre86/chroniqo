package com.luxferre.chroniqo.service;

import com.luxferre.chroniqo.dto.BridgeDaySuggestionDTO;
import com.luxferre.chroniqo.dto.VacationAccountDTO;
import com.luxferre.chroniqo.model.Absence;
import com.luxferre.chroniqo.model.AbsenceType;
import com.luxferre.chroniqo.model.TimeEntry;
import com.luxferre.chroniqo.model.User;
import com.luxferre.chroniqo.repository.AbsenceRepository;
import com.luxferre.chroniqo.repository.TimeEntryRepository;
import com.luxferre.chroniqo.service.user.UserService;
import de.focus_shift.jollyday.core.Holiday;
import de.focus_shift.jollyday.core.HolidayType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Year;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link BridgeDayService}: the bridge-day algorithm is
 * verified against a synthetic calendar — bridge generation from public and
 * custom holidays, flanking absences, blocking time entries, the
 * remaining-vacation check, past-day clipping, ordering and the suggestion
 * cap.
 *
 * <p>Test calendar: Mon–Fri, year 2031, today is Monday 2031-01-06.
 * 2031-05-01 is a Thursday, 2031-06-04 a Wednesday.
 */
@ExtendWith(MockitoExtension.class)
class BridgeDayServiceTest {

    private static final int YEAR = 2031;
    private static final LocalDate TODAY = LocalDate.of(2031, 1, 6);
    private static final LocalDate MAY_DAY = LocalDate.of(2031, 5, 1);
    private static final LocalDate AFTER_MAY_DAY = LocalDate.of(2031, 5, 2);
    private static final LocalDate JUNE_HOLIDAY = LocalDate.of(2031, 6, 4);
    private static final LocalDate AFTER_JUNE_HOLIDAY = LocalDate.of(2031, 6, 5);
    private static final Clock CLOCK = Clock.fixed(TODAY.atTime(12, 0).atZone(ZoneId.of("Europe/Berlin")).toInstant(),
            ZoneId.of("Europe/Berlin"));

    @Mock
    private UserService userService;
    @Mock
    private VacationService vacationService;
    @Mock
    private CustomHolidayService customHolidayService;
    @Mock
    private PublicHolidayService publicHolidayService;
    @Mock
    private AbsenceRepository absenceRepository;
    @Mock
    private TimeEntryRepository timeEntryRepository;

    private BridgeDayService service;
    private User user;

    @BeforeEach
    void setUp() {
        user = new User();
        user.setWorkingDays(EnumSet.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY, DayOfWeek.FRIDAY));
        lenient().when(userService.getCurrentUser()).thenReturn(user);
        lenient().when(customHolidayService.getDays(any(), any(), any())).thenReturn(Map.of());
        service = new BridgeDayService(vacationService, customHolidayService, publicHolidayService,
                absenceRepository, timeEntryRepository, userService, CLOCK);
    }

    /**
     * Configures the public holidays jollyday would return for the planned
     * year and enables automatic holiday detection for the test user.
     *
     * @param dates the public holiday dates
     * @return the holidays also available for name assertions
     */
    private List<Holiday> publicHolidays(LocalDate... dates) {
        user.setCountryCode("DE");
        List<Holiday> holidays = Arrays.stream(dates)
                .map(date -> new Holiday(date, "CHRISTMAS", HolidayType.PUBLIC_HOLIDAY))
                .toList();
        when(publicHolidayService.getHolidaysNew("DE", null, Year.of(YEAR))).thenReturn(Set.copyOf(holidays));
        return holidays;
    }

    private void remainingVacation(int remaining) {
        when(vacationService.getAccount(YEAR)).thenReturn(new VacationAccountDTO(YEAR, 30, 0, 0, remaining));
    }

    private void absences(AbsenceType type, LocalDate... dates) {
        List<Absence> absences = Arrays.stream(dates).map(date -> {
            Absence absence = new Absence();
            absence.setDate(date);
            absence.setType(type);
            return absence;
        }).toList();
        when(absenceRepository.findByUserAndDateBetween(user, TODAY, LocalDate.of(YEAR, 12, 31))).thenReturn(absences);
    }

    private void workedDays(LocalDate... dates) {
        List<TimeEntry> entries = Arrays.stream(dates).map(date -> {
            TimeEntry entry = new TimeEntry();
            entry.setDate(date);
            return entry;
        }).toList();
        when(timeEntryRepository.findByUserAndDateBetween(user, TODAY, LocalDate.of(YEAR, 12, 31))).thenReturn(entries);
    }

    private List<BridgeDaySuggestionDTO> suggestions() {
        return service.getSuggestions(YEAR);
    }

    // =========================================================================
    // getSuggestions
    // =========================================================================

    @Test
    @DisplayName("returns no suggestions for a year that lies completely in the past")
    void yearInThePast_returnsNoSuggestions() {
        assertThat(service.getSuggestions(2030)).isEmpty();
        verifyNoInteractions(absenceRepository, timeEntryRepository, customHolidayService);
    }

    @Test
    @DisplayName("suggests booking the Friday after a Thursday holiday")
    void holidayOnThursday_suggestsBookingTheFriday() {
        publicHolidays(MAY_DAY);
        remainingVacation(15);

        assertThat(suggestions()).anySatisfy(suggestion -> {
            assertThat(suggestion.startDate()).isEqualTo(AFTER_MAY_DAY);
            assertThat(suggestion.endDate()).isEqualTo(AFTER_MAY_DAY);
            assertThat(suggestion.vacationDays()).isEqualTo(1);
            assertThat(suggestion.freeDays()).isEqualTo(4);
            assertThat(suggestion.bookable()).isTrue();
            assertThat(suggestion.holidayNames()).hasSize(1);
        });
    }

    @Test
    @DisplayName("never suggests a booking that does not connect free days")
    void bookingWithoutSurroundingFreeDays_isNotSuggested() {
        remainingVacation(15);

        assertThat(suggestions()).isNotEmpty();
        assertThat(suggestions()).noneMatch(suggestion -> suggestion.freeDays() == suggestion.vacationDays());
    }

    @Test
    @DisplayName("an existing vacation extends the free flank and is not booked again")
    void existingVacation_extendsTheFreeFlank() {
        publicHolidays(LocalDate.of(2031, 5, 8));
        absences(AbsenceType.VACATION, LocalDate.of(2031, 5, 5));
        remainingVacation(15);

        List<BridgeDaySuggestionDTO> suggestions = suggestions();

        assertThat(suggestions).anySatisfy(suggestion -> {
            assertThat(suggestion.startDate()).isEqualTo(LocalDate.of(2031, 5, 9));
            assertThat(suggestion.vacationDays()).isEqualTo(1);
            assertThat(suggestion.freeDays()).isEqualTo(4);
        });
        assertThat(suggestions).noneMatch(suggestion ->
                !suggestion.startDate().isAfter(LocalDate.of(2031, 5, 5))
                        && !suggestion.endDate().isBefore(LocalDate.of(2031, 5, 5)));
    }

    @Test
    @DisplayName("days with booked working time are never part of a suggestion")
    void workedDay_blocksTheBridge() {
        publicHolidays(LocalDate.of(2031, 5, 8));
        workedDays(LocalDate.of(2031, 5, 7));
        remainingVacation(15);

        assertThat(suggestions()).noneMatch(suggestion ->
                !suggestion.startDate().isAfter(LocalDate.of(2031, 5, 7))
                        && !suggestion.endDate().isBefore(LocalDate.of(2031, 5, 7)));
        assertThat(suggestions()).anySatisfy(suggestion -> {
            assertThat(suggestion.startDate()).isEqualTo(LocalDate.of(2031, 5, 9));
            assertThat(suggestion.freeDays()).isEqualTo(4);
        });
    }

    @Test
    @DisplayName("a cost beyond the remaining vacation marks the suggestion as not bookable")
    void costBeyondRemaining_isMarkedNotBookable() {
        publicHolidays(JUNE_HOLIDAY);
        remainingVacation(1);

        List<BridgeDaySuggestionDTO> suggestions = suggestions();

        // Mon-Tue before the Wednesday holiday: 2 vacation days for 5 free days.
        assertThat(suggestions).anySatisfy(suggestion -> {
            assertThat(suggestion.startDate()).isEqualTo(LocalDate.of(2031, 6, 2));
            assertThat(suggestion.endDate()).isEqualTo(LocalDate.of(2031, 6, 3));
            assertThat(suggestion.vacationDays()).isEqualTo(2);
            assertThat(suggestion.freeDays()).isEqualTo(5);
            assertThat(suggestion.bookable()).isFalse();
        });
        assertThat(suggestions).anySatisfy(suggestion -> {
            assertThat(suggestion.vacationDays()).isEqualTo(1);
            assertThat(suggestion.bookable()).isTrue();
        });
    }

    @Test
    @DisplayName("sorts by efficiency with the best one-day bridge first and caps the list")
    void suggestions_areSortedByEfficiencyAndCapped() {
        publicHolidays(MAY_DAY, JUNE_HOLIDAY);
        remainingVacation(15);

        List<BridgeDaySuggestionDTO> suggestions = suggestions();

        assertThat(suggestions).hasSizeLessThanOrEqualTo(BridgeDayService.MAX_SUGGESTIONS);
        assertThat(suggestions.get(0).startDate()).isEqualTo(AFTER_MAY_DAY);
        assertThat(suggestions.get(0).vacationDays()).isEqualTo(1);
        List<Double> efficiencies = suggestions.stream()
                .map(suggestion -> (double) suggestion.freeDays() / suggestion.vacationDays())
                .toList();
        assertThat(efficiencies).isSortedAccordingTo(Comparator.reverseOrder());
    }

    @Test
    @DisplayName("custom days off anchor bridges and carry their name")
    void customHolidays_anchorBridgesAndCarryTheirName() {
        when(customHolidayService.getDays(user, TODAY, LocalDate.of(YEAR, 12, 31)))
                .thenReturn(Map.of(MAY_DAY, "Team offsite"));
        remainingVacation(15);

        assertThat(suggestions()).anySatisfy(suggestion -> {
            assertThat(suggestion.startDate()).isEqualTo(AFTER_MAY_DAY);
            assertThat(suggestion.vacationDays()).isEqualTo(1);
            assertThat(suggestion.freeDays()).isEqualTo(4);
            assertThat(suggestion.holidayNames()).containsExactly("Team offsite");
        });
    }

    @Test
    @DisplayName("holiday names are localized and de-duplicated across the free period")
    void holidayNames_areLocalizedAndDeDuplicated() {
        List<Holiday> holidays = publicHolidays(JUNE_HOLIDAY, LocalDate.of(2031, 6, 3));
        remainingVacation(15);
        String christmas = holidays.getFirst().getDescription(Locale.ENGLISH);

        assertThat(suggestions()).anySatisfy(suggestion -> {
            assertThat(suggestion.startDate()).isEqualTo(AFTER_JUNE_HOLIDAY);
            assertThat(suggestion.holidayNames()).containsExactly(christmas);
        });
    }

    @Test
    @DisplayName("ignores every day before today when planning the current year")
    void currentYear_ignoresDaysBeforeToday() {
        LocalDate midYear = LocalDate.of(2031, 6, 1);
        Clock midYearClock = Clock.fixed(midYear.atTime(12, 0).atZone(ZoneId.of("Europe/Berlin")).toInstant(),
                ZoneId.of("Europe/Berlin"));
        service = new BridgeDayService(vacationService, customHolidayService, publicHolidayService,
                absenceRepository, timeEntryRepository, userService, midYearClock);
        when(absenceRepository.findByUserAndDateBetween(user, midYear, LocalDate.of(YEAR, 12, 31))).thenReturn(List.of());
        when(timeEntryRepository.findByUserAndDateBetween(user, midYear, LocalDate.of(YEAR, 12, 31))).thenReturn(List.of());
        publicHolidays(JUNE_HOLIDAY);
        remainingVacation(15);

        List<BridgeDaySuggestionDTO> suggestions = suggestions();

        assertThat(suggestions).noneMatch(suggestion -> suggestion.startDate().isBefore(midYear));
        // The June holiday is still ahead; its bridges are suggested, the past is not.
        assertThat(suggestions).anySatisfy(suggestion -> {
            assertThat(suggestion.startDate()).isEqualTo(LocalDate.of(2031, 6, 2));
            assertThat(suggestion.endDate()).isEqualTo(LocalDate.of(2031, 6, 3));
        });
    }

    @Test
    @DisplayName("a user without holiday detection still gets bridges from weekends and absences")
    void withoutCountryCode_weekendsAndAbsencesStillBridge() {
        user.setCountryCode(null);
        absences(AbsenceType.SICK, LocalDate.of(2031, 5, 8));
        remainingVacation(15);

        assertThat(suggestions()).anySatisfy(suggestion -> {
            assertThat(suggestion.startDate()).isEqualTo(LocalDate.of(2031, 5, 9));
            assertThat(suggestion.freeDays()).isEqualTo(4);
        });
        assertThat(suggestions()).allSatisfy(suggestion -> assertThat(suggestion.holidayNames()).isEmpty());
    }

    @Test
    @DisplayName("suggests at most the configured number of candidates")
    void moreCandidatesThanTheCap_areLimited() {
        // Eleven Thursday holidays between March and November create eleven one-day bridges.
        List<LocalDate> thursdays = LocalDate.of(2031, 3, 6).datesUntil(LocalDate.of(2031, 12, 1))
                .filter(date -> date.getDayOfWeek() == DayOfWeek.THURSDAY)
                .limit(11)
                .collect(Collectors.toList());
        user.setCountryCode("DE");
        when(publicHolidayService.getHolidaysNew("DE", null, Year.of(YEAR)))
                .thenReturn(thursdays.stream()
                        .map(date -> new Holiday(date, "CHRISTMAS", HolidayType.PUBLIC_HOLIDAY))
                        .collect(Collectors.toUnmodifiableSet()));
        remainingVacation(15);

        assertThat(suggestions()).hasSize(BridgeDayService.MAX_SUGGESTIONS);
    }
}
