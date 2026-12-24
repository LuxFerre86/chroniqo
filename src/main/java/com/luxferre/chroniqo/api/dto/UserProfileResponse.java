package com.luxferre.chroniqo.api.dto;

import com.luxferre.chroniqo.model.User;
import com.luxferre.chroniqo.util.WeekStart;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Profile of the authenticated user.
 *
 * @param email             the account's email address (immutable)
 * @param firstName         the user's first name
 * @param lastName          the user's last name
 * @param weeklyTargetHours the weekly target in hours with one decimal place
 * @param workingDays       the configured working days
 * @param firstDayOfWeek    the first day of the calendar week
 * @param countryCode       ISO 3166-1 alpha-2 country code, {@code null} when holiday detection is off
 * @param subdivisionCode   full ISO 3166-2 subdivision code, {@code null} for nationwide holidays only
 * @param language          the UI/e-mail language ({@code en} or {@code de})
 * @param twoFactorEnabled  whether the second factor (TOTP) is active for the account
 * @param createdAt         when the account was created
 * @param lastLoginAt       when the user last logged in
 */
public record UserProfileResponse(@NotNull String email,
                                  @NotNull String firstName,
                                  @NotNull String lastName,
                                  @NotNull BigDecimal weeklyTargetHours,
                                  @NotNull List<DayOfWeek> workingDays,
                                  @NotNull DayOfWeek firstDayOfWeek,
                                  @Schema(nullable = true) String countryCode,
                                  @Schema(nullable = true) String subdivisionCode,
                                  @Schema(nullable = true) String language,
                                  boolean twoFactorEnabled,
                                  @Schema(nullable = true) LocalDateTime createdAt,
                                  @Schema(nullable = true) LocalDateTime lastLoginAt) {

    /**
     * Maps a {@link User} entity to its API representation.
     *
     * @param user the user entity
     * @return the profile response
     */
    public static UserProfileResponse of(User user) {
        return new UserProfileResponse(
                user.getEmail(),
                user.getFirstName(),
                user.getLastName(),
                user.getWeeklyTargetHours(),
                List.copyOf(user.getWorkingDaysOrDefault()),
                WeekStart.forCountry(user.getCountryCode()),
                user.getCountryCode(),
                user.getSubdivisionCode(),
                user.getLanguage(),
                user.isTotpEnabled(),
                user.getCreatedAt(),
                user.getLastLoginAt());
    }
}
