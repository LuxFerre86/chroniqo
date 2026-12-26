package com.luxferre.chroniqo.api.dto;

import com.luxferre.chroniqo.dto.WeeklyProgressDTO;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * Everything the dashboard needs in a single response.
 *
 * @param today                today's summary
 * @param week                 summaries of the current week
 * @param lastOpenWorkday      the most recent configured workday before today
 *                             without any time entry and without an absence,
 *                             or {@code null} when every workday of the lookback
 *                             window is booked
 * @param currentBalanceMinutes running balance from the start of the year until today
 * @param weeklyProgress       progress towards the weekly target
 */
public record DashboardResponse(@Schema(nullable = true) DaySummaryResponse today,
                                @NotNull List<DaySummaryResponse> week,
                                @Schema(nullable = true) DaySummaryResponse lastOpenWorkday,
                                @NotNull int currentBalanceMinutes,
                                @NotNull WeeklyProgressDTO weeklyProgress) {
}
