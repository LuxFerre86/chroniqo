-- AUTH-2: opt-in TOTP two-factor authentication.
-- The TOTP secret is stored AES-256-GCM encrypted (key from TOTP_ENCRYPTION_KEY), never in
-- plaintext. totp_last_used_step prevents replay of a code within (and after) its 30 s window.
-- Recovery codes are stored exclusively as SHA-256 hashes (SEC-1 standard); the plaintext is
-- shown to the user exactly once when the codes are generated.

ALTER TABLE `users`
    ADD COLUMN `totp_secret_cipher`   varchar(512) DEFAULT NULL,
    ADD COLUMN `totp_enabled`         boolean      NOT NULL DEFAULT FALSE,
    ADD COLUMN `totp_last_used_step`  bigint       DEFAULT NULL;

CREATE TABLE `recovery_codes` (
    `id`         bigint      NOT NULL AUTO_INCREMENT,
    `user_id`    char(36)    NOT NULL,
    `code_hash`  varchar(64) NOT NULL,
    `created_at` timestamp   NOT NULL,
    `used_at`    timestamp   DEFAULT NULL,
    PRIMARY KEY (`id`),
    CONSTRAINT `fk_recovery_codes_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX `idx_recovery_codes_user` ON `recovery_codes` (`user_id`);
