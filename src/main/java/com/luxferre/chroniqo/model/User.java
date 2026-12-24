package com.luxferre.chroniqo.model;

import com.luxferre.chroniqo.i18n.Messages;
import com.luxferre.chroniqo.config.DefaultUserDetailsService;
import com.luxferre.chroniqo.service.user.LoginAttemptService;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * JPA entity representing an application user.
 *
 * <p>Authentication state is controlled by {@code enabled} (set to
 * {@code true} after email verification) and {@code lockedUntil} (set by
 * {@link LoginAttemptService} after too many failed login attempts). Both flags
 * are evaluated by {@link DefaultUserDetailsService} on every authentication
 * request.
 *
 * <p>The set of configured working days ({@code workingDays}) determines on
 * which days of the week the user is expected to work. It defaults to Monday
 * through Friday and is used by
 * {@link com.luxferre.chroniqo.service.SummaryService} to compute daily targets
 * and the running time balance.
 *
 * <p>Public holiday detection is driven by {@code countryCode} (ISO 3166-1
 * alpha-2, e.g. {@code "DE"}) and {@code subdivisionCode} (full ISO 3166-2,
 * e.g. {@code "DE-BY"}). When {@code countryCode} is {@code null} automatic
 * holiday detection is disabled.
 *
 * @author Luxferre86
 * @since 14.02.2026
 */
@Getter
@Setter
@Entity
@Table(name = "users")
@NoArgsConstructor
public class User {

    /**
     * Default working days: Monday through Friday.
     */
    public static final Set<DayOfWeek> DEFAULT_WORKING_DAYS =
            EnumSet.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                    DayOfWeek.THURSDAY, DayOfWeek.FRIDAY);

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String passwordHash;

    @Column(nullable = false)
    private String firstName;

    @Column(nullable = false)
    private String lastName;

    @Column(nullable = false, precision = 4, scale = 1)
    private BigDecimal weeklyTargetHours = BigDecimal.ZERO;

    /**
     * Sets the user's weekly working-hour target.
     *
     * @param weeklyTargetHours the target in hours with at most one decimal place (e.g. 37.5); must be in [0, 80]
     * @throws IllegalArgumentException if the value is null, outside [0, 80] or has more than one decimal place
     */
    public void setWeeklyTargetHours(BigDecimal weeklyTargetHours) {
        if (weeklyTargetHours == null
                || weeklyTargetHours.signum() < 0
                || weeklyTargetHours.compareTo(BigDecimal.valueOf(80)) > 0) {
            throw new IllegalArgumentException(
                    "weeklyTargetHours must be between 0 and 80, got: "
                            + weeklyTargetHours);
        }
        if (weeklyTargetHours.stripTrailingZeros().scale() > 1) {
            throw new IllegalArgumentException(
                    "weeklyTargetHours must have at most one decimal place, got: "
                            + weeklyTargetHours);
        }
        this.weeklyTargetHours = weeklyTargetHours.setScale(1, RoundingMode.UNNECESSARY);
    }

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_workdays", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "workday")
    @Enumerated(EnumType.STRING)
    private List<DayOfWeek> workingDays;

    /**
     * ISO 3166-1 alpha-2 country code for public holiday resolution
     * (e.g. {@code "DE"} for Germany). {@code null} disables automatic
     * public holiday detection.
     */
    private String countryCode;

    /**
     * Full ISO 3166-2 subdivision code for state/region-specific holidays
     * (e.g. {@code "DE-BY"} for Bavaria). {@code null} means only nationwide
     * holidays of the configured country are applied.
     */
    private String subdivisionCode;

    // ===== Authentication Fields =====

    @Column(nullable = false)
    private boolean enabled = false;

    /** UI/e-mail language (ISO 639-1, {@code en} or {@code de}). */
    @Column(nullable = false, length = 5)
    @org.hibernate.annotations.ColumnDefault("'en'")
    private String language = "en";

    /**
     * If set, the account is locked until this timestamp.
     * Null means the account is not locked.
     */
    private LocalDateTime lockedUntil;

    private LocalDateTime createdAt;

    private LocalDateTime lastLoginAt;

    // Password Reset
    /**
     * SHA-256 hash of the current password-reset token. The plaintext token is
     * only delivered by email and never stored. {@code null} means no reset is
     * pending.
     */
    private String resetTokenHash;
    private LocalDateTime resetTokenExpiryDate;

    // Email Verification
    /**
     * SHA-256 hash of the current email-verification token. The plaintext
     * token is only delivered by email and never stored. {@code null} means no
     * verification is pending.
     */
    private String verificationTokenHash;
    private LocalDateTime verificationTokenExpiryDate;

    // Two-Factor Authentication (TOTP)
    /**
     * AES-256-GCM encrypted TOTP secret (Base64 encoded initialisation vector
     * followed by ciphertext). {@code null} means TOTP is not set up. The
     * encryption key is supplied via the {@code TOTP_ENCRYPTION_KEY}
     * environment variable.
     */
    @Column(name = "totp_secret_cipher", length = 512)
    private String totpSecretCipher;

    /**
     * Whether the second factor is active. {@code true} only after the user
     * confirmed a setup with a valid code; a generated but unconfirmed secret
     * stays {@code false}.
     */
    @Column(name = "totp_enabled", nullable = false)
    @org.hibernate.annotations.ColumnDefault("false")
    private boolean totpEnabled = false;

    /**
     * Unix-time step (30 s units) of the most recently accepted TOTP code.
     * Codes for the same or an earlier step are rejected to prevent replay.
     */
    @Column(name = "totp_last_used_step")
    private Long totpLastUsedStep;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }

    /**
     * Returns the user's configured working days as a {@link Set}, falling
     * back to {@link #DEFAULT_WORKING_DAYS} (Monday–Friday) when none have
     * been configured yet.
     *
     * @return non-null, non-empty set of working days
     */
    public Set<DayOfWeek> getWorkingDaysOrDefault() {
        if (workingDays == null || workingDays.isEmpty()) {
            return DEFAULT_WORKING_DAYS;
        }
        return EnumSet.copyOf(workingDays);
    }

    /**
     * Replaces the user's working days with the given set.
     *
     * @param days the new working days; must not be null or empty
     * @throws IllegalArgumentException if {@code days} is null or empty
     */
    public void setWorkingDays(Set<DayOfWeek> days) {
        if (days == null || days.isEmpty()) {
            throw new IllegalArgumentException(
                    Messages.get("error.workingDays.required"));
        }
        this.workingDays = days.stream().sorted().collect(Collectors.toList());
    }

    /**
     * Returns true if the account is currently locked.
     * A lock expires automatically once {@code lockedUntil} is in the past.
     */
    public boolean isAccountLocked() {
        return lockedUntil != null && !lockedUntil.isBefore(LocalDateTime.now());
    }

    /**
     * Returns the user's full display name as "{@code firstName lastName}".
     *
     * @return first and last name separated by a single space
     */
    public String getFullName() {
        return firstName + " " + lastName;
    }
}
