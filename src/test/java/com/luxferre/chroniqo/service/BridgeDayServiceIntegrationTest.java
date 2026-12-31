package com.luxferre.chroniqo.service;

import com.luxferre.chroniqo.dto.AbsenceRequest;
import com.luxferre.chroniqo.dto.BridgeDaySuggestionDTO;
import com.luxferre.chroniqo.model.AbsenceType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration test for {@link BridgeDayService} against the real calendar
 * stack (H2 database, jollyday). Test user: Mon–Fri, Germany/Berlin.
 * 2031-04-28 is a Monday, 2031-05-01 a Thursday public holiday.
 */
@SpringBootTest
@Transactional
@WithMockUser("test@gmail.com")
class BridgeDayServiceIntegrationTest {

    private static final int YEAR = 2031;
    private static final LocalDate MAY_DAY = LocalDate.of(2031, 5, 1);
    private static final LocalDate FRIDAY_AFTER_MAY_DAY = LocalDate.of(2031, 5, 2);

    @Autowired
    private BridgeDayService bridgeDayService;
    @Autowired
    private AbsenceService absenceService;
    @Autowired
    private VacationService vacationService;

    @Test
    void mayDay_suggestsBookingTheFriday() {
        assertThat(bridgeDayService.getSuggestions(YEAR)).anySatisfy(suggestion -> {
            assertThat(suggestion.startDate()).isEqualTo(FRIDAY_AFTER_MAY_DAY);
            assertThat(suggestion.endDate()).isEqualTo(FRIDAY_AFTER_MAY_DAY);
            assertThat(suggestion.vacationDays()).isEqualTo(1);
            assertThat(suggestion.freeDays()).isEqualTo(4);
            assertThat(suggestion.bookable()).isTrue();
            assertThat(suggestion.holidayNames()).hasSize(1);
        });
    }

    @Test
    void bookedVacation_neverBecomesPartOfASuggestion() {
        vacationService.setEntitlement(YEAR, 30);
        absenceService.saveAbsence(new AbsenceRequest(LocalDate.of(2031, 4, 28), LocalDate.of(2031, 4, 28),
                AbsenceType.VACATION));

        List<BridgeDaySuggestionDTO> suggestions = bridgeDayService.getSuggestions(YEAR);
        assertThat(suggestions).isNotEmpty();
        assertThat(suggestions).noneMatch(suggestion ->
                !suggestion.startDate().isAfter(LocalDate.of(2031, 4, 28))
                        && !suggestion.endDate().isBefore(LocalDate.of(2031, 4, 28)));
    }

    @Test
    void pastYear_yieldsNoSuggestions() {
        assertThat(bridgeDayService.getSuggestions(2025)).isEmpty();
    }
}
