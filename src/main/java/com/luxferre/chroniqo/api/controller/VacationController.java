package com.luxferre.chroniqo.api.controller;

import com.luxferre.chroniqo.api.dto.VacationEntitlementRequest;
import com.luxferre.chroniqo.dto.BridgeDaySuggestionDTO;
import com.luxferre.chroniqo.dto.VacationAccountDTO;
import com.luxferre.chroniqo.i18n.Messages;
import com.luxferre.chroniqo.service.BridgeDayService;
import com.luxferre.chroniqo.service.VacationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Endpoints for the vacation account of the authenticated user.
 *
 * @author Luxferre86
 * @since 15.11.2026
 */
@RestController
@RequestMapping("/api/vacation")
@RequiredArgsConstructor
public class VacationController {

    private static final int MIN_YEAR = 2000;
    private static final int MAX_YEAR = 2100;

    private final VacationService vacationService;
    private final BridgeDayService bridgeDayService;

    /**
     * Returns entitlement, taken, planned and remaining vacation days of a year.
     *
     * @param year the calendar year
     * @return the vacation account
     */
    @GetMapping
    public VacationAccountDTO account(@RequestParam int year) {
        requireValidYear(year);
        return vacationService.getAccount(year);
    }

    /**
     * Returns bridge-day suggestions for a year: ranges where booking few
     * vacation days creates a long continuous free period, best first.
     *
     * @param year the calendar year to plan
     * @return the suggestions, highest efficiency first
     */
    @GetMapping("/bridge-days")
    public List<BridgeDaySuggestionDTO> bridgeDays(@RequestParam int year) {
        requireValidYear(year);
        return bridgeDayService.getSuggestions(year);
    }

    /**
     * Sets the annual vacation entitlement of a year.
     *
     * @param request the year and the entitlement in whole days
     */
    @PutMapping("/entitlement")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void setEntitlement(@Valid @RequestBody VacationEntitlementRequest request) {
        vacationService.setEntitlement(request.year(), request.days());
    }

    /**
     * Rejects years outside the supported planning range.
     *
     * @param year the requested calendar year
     * @throws IllegalArgumentException when the year is outside {@value #MIN_YEAR}..{@value #MAX_YEAR}
     */
    private static void requireValidYear(int year) {
        if (year < MIN_YEAR || year > MAX_YEAR) {
            throw new IllegalArgumentException(Messages.get("error.year.range"));
        }
    }
}
