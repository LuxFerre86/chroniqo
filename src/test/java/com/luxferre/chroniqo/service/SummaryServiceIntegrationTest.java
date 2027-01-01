package com.luxferre.chroniqo.service;

import com.luxferre.chroniqo.dto.DaySummaryDTO;
import com.luxferre.chroniqo.model.Absence;
import com.luxferre.chroniqo.model.AbsenceType;
import com.luxferre.chroniqo.model.TimeEntry;
import com.luxferre.chroniqo.model.TimeEntryStatus;
import com.luxferre.chroniqo.model.User;
import de.focus_shift.jollyday.core.Holiday;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.AutoConfigureTestEntityManager;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.time.temporal.WeekFields;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
@AutoConfigureTestEntityManager
@WithMockUser("test@gmail.com")
public class SummaryServiceIntegrationTest {

    @Autowired
    private SummaryService summaryService;

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private PublicHolidayService publicHolidayService;

    private User testUser;

    @BeforeEach
    public void setup() {
        testUser = entityManager.find(User.class, "a0000000-0000-0000-0000-000000000001");
        LocaleContextHolder.setLocale(Locale.GERMANY);
    }

    @AfterEach
    public void resetLocale() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    public void getToday_withPresentTimeEntry() {
        entityManager.persist(createTimeEntry(LocalDate.now()));

        DaySummaryDTO daySummaryDTO = summaryService.getToday();

        assertDaySummaryDTO(daySummaryDTO, LocalDate.now());
    }

    @Test
    public void getToday_withTimeEntryNotPresent() {
        DaySummaryDTO daySummaryDTO = summaryService.getToday();

        assertThat(daySummaryDTO).isNotNull();
        assertThat(daySummaryDTO.date()).isEqualTo(LocalDate.now());
        assertThat(daySummaryDTO.workedMinutes()).isEqualTo(0);
        if (!daySummaryDTO.isWorkday()) {
            assertThat(daySummaryDTO.targetMinutes()).isEqualTo(0);
            assertThat(daySummaryDTO.balanceMinutes()).isEqualTo(0);
        } else {
            assertThat(daySummaryDTO.targetMinutes()).isEqualTo(468);
            assertThat(daySummaryDTO.balanceMinutes()).isEqualTo(-468);
        }
    }

    @Test
    public void getCurrentWeek_withPresentTimeEntries() {
        List<TimeEntry> timeEntries = addCurrentWeekTestData();

        List<DaySummaryDTO> daySummaryDTOs = summaryService.getCurrentWeek();

        assertThat(daySummaryDTOs).isNotNull().hasSize(timeEntries.size());
        IntStream.range(0, timeEntries.size()).forEach(i -> assertDaySummaryDTO(daySummaryDTOs.get(i), timeEntries.get(i).getDate()));
    }

    @Test
    public void getSummary_currentYear() {
        int currentYear = LocalDate.now().getYear();
        LocalDate yearEnd = LocalDate.now().with(TemporalAdjusters.lastDayOfYear());
        List<TimeEntry> timeEntries = LocalDate.of(currentYear, 1, 1).datesUntil(yearEnd.plusDays(1)).map(this::createTimeEntry).toList();
        timeEntries.forEach(entityManager::persist);

        List<DaySummaryDTO> daySummaryDTOs = summaryService.getSummary(currentYear);

        assertThat(daySummaryDTOs).isNotNull().hasSize(timeEntries.size());
        IntStream.range(0, timeEntries.size()).forEach(i -> assertDaySummaryDTO(daySummaryDTOs.get(i), timeEntries.get(i).getDate()));
    }

    @Test
    public void getSummary_fromStartOfYearToIncludingToday() {
        int currentYear = LocalDate.now().getYear();
        List<TimeEntry> timeEntries = LocalDate.of(currentYear, 1, 1).datesUntil(LocalDate.now().plusDays(1)).map(this::createTimeEntry).toList();
        timeEntries.forEach(entityManager::persist);

        List<DaySummaryDTO> daySummaryDTOs = summaryService.getSummary(LocalDate.of(currentYear, 1, 1), LocalDate.now());

        assertThat(daySummaryDTOs).isNotNull().hasSize(timeEntries.size());
        IntStream.range(0, timeEntries.size()).forEach(i -> assertDaySummaryDTO(daySummaryDTOs.get(i), timeEntries.get(i).getDate()));
    }

    @Test
    public void getToday_startTimeFuture() {
        TimeEntry timeEntry = new TimeEntry();
        timeEntry.setDate(LocalDate.now());
        timeEntry.setStartTime(LocalTime.now().plusMinutes(15));
        timeEntry.setUser(testUser);
        timeEntry.setStatus(TimeEntryStatus.STARTED);
        entityManager.persist(timeEntry);

        DaySummaryDTO daySummaryDTO = summaryService.getToday();

        assertThat(daySummaryDTO).isNotNull();
        assertThat(daySummaryDTO.date()).isEqualTo(LocalDate.now());
        assertThat(daySummaryDTO.workedMinutes()).isEqualTo(0);
        if (!daySummaryDTO.isWorkday()) {
            assertThat(daySummaryDTO.targetMinutes()).isEqualTo(0);
            assertThat(daySummaryDTO.balanceMinutes()).isEqualTo(0);
        } else {
            assertThat(daySummaryDTO.targetMinutes()).isEqualTo(468);
            assertThat(daySummaryDTO.balanceMinutes()).isEqualTo(-468);
        }
    }

    @Test
    public void findLastOpenWorkday_onlyMostRecentWorkdayOpen_returnsIt() {
        List<LocalDate> candidates = openWorkdayCandidates();

        candidates.stream().skip(1).forEach(day -> entityManager.persist(createTimeEntry(day)));

        DaySummaryDTO result = summaryService.findLastOpenWorkday();

        assertThat(result).isNotNull();
        assertThat(result.date()).isEqualTo(candidates.getFirst());
        assertThat(result.isWorkday()).isTrue();
        assertThat(result.workedMinutes()).isZero();
    }

    @Test
    public void findLastOpenWorkday_allWorkdaysBooked_returnsNull() {
        openWorkdayCandidates().forEach(day -> entityManager.persist(createTimeEntry(day)));

        assertThat(summaryService.findLastOpenWorkday()).isNull();
    }

    @Test
    public void findLastOpenWorkday_absenceOnMostRecentWorkday_skipsToOlderOpenWorkday() {
        List<LocalDate> candidates = openWorkdayCandidates();
        LocalDate absentDay = candidates.getFirst();
        LocalDate expectedOpenDay = candidates.get(1);
        candidates.stream().skip(2).forEach(day -> entityManager.persist(createTimeEntry(day)));
        entityManager.persist(createAbsence(absentDay, AbsenceType.VACATION));

        DaySummaryDTO result = summaryService.findLastOpenWorkday();

        assertThat(result).isNotNull();
        assertThat(result.date()).isEqualTo(expectedOpenDay);
    }

    @Test
    public void getWeekSummary_aggregatesWeekUpToFridayAndYearBalance() {
        // Week Mon 2030-12-30 through Fri 2031-01-03; 2031-01-01 is a public holiday.
        entityManager.persist(createTimeEntryWithTimes(
                LocalDate.of(2030, 12, 30), LocalTime.of(8, 0), LocalTime.of(16, 0)));

        SummaryService.WeekSummary summary = summaryService.getWeekSummary(testUser, LocalDate.of(2031, 1, 3));

        assertThat(summary.workedMinutes()).isEqualTo(480);
        assertThat(summary.targetMinutes()).isEqualTo(4 * 468);
        assertThat(summary.expectedWorkdays()).isEqualTo(4);
        assertThat(summary.incompleteWorkdays()).isEqualTo(3);
        assertThat(summary.yearBalanceMinutes()).isEqualTo(-2 * 468);
    }

    @Test
    public void getWeekSummary_absenceDayIsNotCountedIncomplete() {
        entityManager.persist(createTimeEntryWithTimes(
                LocalDate.of(2030, 12, 30), LocalTime.of(8, 0), LocalTime.of(16, 0)));
        entityManager.persist(createAbsence(LocalDate.of(2031, 1, 3), AbsenceType.VACATION));

        SummaryService.WeekSummary summary = summaryService.getWeekSummary(testUser, LocalDate.of(2031, 1, 3));

        assertThat(summary.workedMinutes()).isEqualTo(480);
        assertThat(summary.targetMinutes()).isEqualTo(3 * 468);
        assertThat(summary.expectedWorkdays()).isEqualTo(3);
        assertThat(summary.incompleteWorkdays()).isEqualTo(2);
        assertThat(summary.yearBalanceMinutes()).isEqualTo(-468);
    }

    /**
     * All configured, non-holiday workdays within the gap-detection window,
     * newest first — the days {@code findLastOpenWorkday} may return.
     */
    private List<LocalDate> openWorkdayCandidates() {
        LocalDate today = LocalDate.now();
        Set<DayOfWeek> workingDays = testUser.getWorkingDaysOrDefault();
        return today.minusDays(SummaryService.OPEN_WORKDAY_LOOKBACK_DAYS)
                .datesUntil(today)
                .filter(date -> workingDays.contains(date.getDayOfWeek()))
                .filter(date -> !publicHolidayService.isHoliday(
                        date, testUser.getCountryCode(), testUser.getSubdivisionCode()))
                .sorted(Comparator.reverseOrder())
                .toList();
    }

    private Absence createAbsence(LocalDate date, AbsenceType type) {
        Absence absence = new Absence();
        absence.setDate(date);
        absence.setType(type);
        absence.setUser(testUser);
        return absence;
    }

    private void assertDaySummaryDTO(DaySummaryDTO daySummaryDTO, LocalDate date) {
        assertThat(daySummaryDTO).isNotNull();
        assertThat(daySummaryDTO.date()).isEqualTo(date);
        Optional<Holiday> holiday = publicHolidayService.getHoliday(date, testUser.getCountryCode(), testUser.getSubdivisionCode());
        if (!daySummaryDTO.isWorkday() || holiday.isPresent()) {
            assertThat(daySummaryDTO.workedMinutes()).isEqualTo(560);
            assertThat(daySummaryDTO.targetMinutes()).isEqualTo(0);
            assertThat(daySummaryDTO.balanceMinutes()).isEqualTo(560);
        } else {
            assertThat(daySummaryDTO.workedMinutes()).isEqualTo(560);
            assertThat(daySummaryDTO.targetMinutes()).isEqualTo(468);
            assertThat(daySummaryDTO.balanceMinutes()).isEqualTo(92);
        }
    }

    private List<TimeEntry> addCurrentWeekTestData() {
        LocalDate today = LocalDate.now();
        WeekFields weekFields = WeekFields.of(Locale.GERMANY);
        LocalDate weekStart = today.with(weekFields.dayOfWeek(), 1);
        LocalDate weekEnd = today.with(weekFields.dayOfWeek(), 7);
        List<TimeEntry> list = weekStart.datesUntil(weekEnd.plusDays(1L)).map(this::createTimeEntry).toList();
        list.forEach(entityManager::persist);
        return list;
    }

    private TimeEntry createTimeEntry(LocalDate date) {
        TimeEntry timeEntry = new TimeEntry();
        timeEntry.setStatus(TimeEntryStatus.COMPLETED);
        timeEntry.setDate(date);
        timeEntry.setStartTime(LocalTime.of(7, 15));
        timeEntry.setEndTime(LocalTime.of(17, 45));
        timeEntry.setBreakMinutes(70);
        timeEntry.setUser(testUser);
        timeEntry.setCreatedAt(date.atTime(LocalTime.of(18, 0)));
        timeEntry.setCompletedAt(date.atTime(LocalTime.of(18, 0)));
        return timeEntry;
    }

    private TimeEntry createTimeEntryWithTimes(LocalDate date, LocalTime start, LocalTime end) {
        TimeEntry timeEntry = new TimeEntry();
        timeEntry.setStatus(TimeEntryStatus.COMPLETED);
        timeEntry.setDate(date);
        timeEntry.setStartTime(start);
        timeEntry.setEndTime(end);
        timeEntry.setUser(testUser);
        timeEntry.setCreatedAt(date.atTime(LocalTime.of(18, 0)));
        timeEntry.setCompletedAt(date.atTime(LocalTime.of(18, 0)));
        return timeEntry;
    }
}
