-- SEC-3: revocable, DB-backed remember-me tokens.
-- One row per remembered device ("series"); the token value is stored only as
-- a SHA-256 hash (SEC-1 standard). Existing signed remember-me cookies use a
-- different format and stop working; affected users simply log in again.

CREATE TABLE `remember_me_tokens` (
    `series`       varchar(64)  NOT NULL,
    `user_id`      char(36)     NOT NULL,
    `username`     varchar(255) NOT NULL,
    `token_hash`   varchar(64)  NOT NULL,
    `device_label` varchar(120)          DEFAULT NULL,
    `last_used`    timestamp    NOT NULL,
    PRIMARY KEY (`series`),
    CONSTRAINT `fk_remember_me_tokens_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX `idx_remember_me_tokens_username`
    ON `remember_me_tokens` (`username`);
