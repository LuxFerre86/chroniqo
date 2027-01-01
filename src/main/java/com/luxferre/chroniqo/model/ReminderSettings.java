package com.luxferre.chroniqo.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Reminder preferences of a user plus the bookkeeping that prevents
 * duplicate notifications.
 *
 * @author Luxferre86
 * @since 15.11.2026
 */
@Getter
@Setter
@Entity
@Table(name = "reminder_settings",
        uniqueConstraints = @UniqueConstraint(name = "uk_reminder_settings_user", columnNames = "user_id"))
@NoArgsConstructor
public class ReminderSettings {

    public static final LocalTime DEFAULT_START_TIME = LocalTime.of(9, 0);
    public static final int DEFAULT_END_AFTER_HOURS = 10;
    public static final LocalTime DEFAULT_WEEK_SUMMARY_TIME = LocalTime.of(20, 0);

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "start_enabled", nullable = false)
    private boolean startEnabled = true;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime = DEFAULT_START_TIME;

    @Column(name = "end_enabled", nullable = false)
    private boolean endEnabled = true;

    @Column(name = "end_after_hours", nullable = false)
    private int endAfterHours = DEFAULT_END_AFTER_HOURS;

    /**
     * Whether the weekly summary push fires on Friday afternoon. Opt-in, so it
     * stays {@code false} unless the user enables it explicitly.
     */
    @Column(name = "week_summary_enabled", nullable = false)
    private boolean weekSummaryEnabled = false;

    /**
     * Wall-clock time from which the weekly summary may fire on Friday.
     */
    @Column(name = "week_summary_time", nullable = false)
    private LocalTime weekSummaryTime = DEFAULT_WEEK_SUMMARY_TIME;

    /**
     * The Friday the weekly summary was last sent for, or {@code null} while
     * none was sent yet.
     */
    @Column(name = "last_week_summary_date")
    private LocalDate lastWeekSummaryDate;

    @Column(name = "last_start_reminder_date")
    private LocalDate lastStartReminderDate;

    @Column(name = "last_end_reminder_entry_id", length = 36)
    private String lastEndReminderEntryId;
}
