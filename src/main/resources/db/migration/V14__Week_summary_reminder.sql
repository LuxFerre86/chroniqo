-- B-18: opt-in weekly summary push on Friday afternoon. Disabled by default;
-- the configured time defaults to 20:00 and last_week_summary_date keeps the
-- bookkeeping to send the summary at most once per Friday.

ALTER TABLE `reminder_settings`
    ADD COLUMN `week_summary_enabled`   boolean NOT NULL DEFAULT FALSE,
    ADD COLUMN `week_summary_time`      time    NOT NULL DEFAULT '20:00:00',
    ADD COLUMN `last_week_summary_date` date    DEFAULT NULL;
