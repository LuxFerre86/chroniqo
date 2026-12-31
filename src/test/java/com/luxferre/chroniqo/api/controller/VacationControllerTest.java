package com.luxferre.chroniqo.api.controller;

import com.luxferre.chroniqo.dto.BridgeDaySuggestionDTO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.test.context.support.WithMockUser;

import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WithMockUser("test@gmail.com")
@DisplayName("VacationController")
class VacationControllerTest extends AbstractApiControllerTest {

    @Test
    void bridgeDays_returnsTheSuggestionsOfTheService() throws Exception {
        when(bridgeDayService.getSuggestions(2031)).thenReturn(List.of(new BridgeDaySuggestionDTO(
                LocalDate.of(2031, 5, 2), LocalDate.of(2031, 5, 2), 1, 4, true, List.of("Labour Day"))));

        mockMvc.perform(get("/api/vacation/bridge-days").param("year", "2031"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].startDate").value("2031-05-02"))
                .andExpect(jsonPath("$[0].endDate").value("2031-05-02"))
                .andExpect(jsonPath("$[0].vacationDays").value(1))
                .andExpect(jsonPath("$[0].freeDays").value(4))
                .andExpect(jsonPath("$[0].bookable").value(true))
                .andExpect(jsonPath("$[0].holidayNames[0]").value("Labour Day"));
    }

    @Test
    void bridgeDays_yearOutOfRange_returns400() throws Exception {
        mockMvc.perform(get("/api/vacation/bridge-days").param("year", "2101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));

        verify(bridgeDayService, never()).getSuggestions(anyInt());
    }
}
