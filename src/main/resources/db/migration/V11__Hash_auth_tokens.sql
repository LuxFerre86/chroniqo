-- SEC-1: store auth tokens only as SHA-256 hashes.
-- Existing plaintext tokens are invalidated (not re-hashed); users must
-- re-request verification or password-reset emails after this upgrade.

ALTER TABLE `users` ADD COLUMN `reset_token_hash` varchar(64) DEFAULT NULL;
ALTER TABLE `users` ADD COLUMN `verification_token_hash` varchar(64) DEFAULT NULL;

UPDATE `users` SET
    `reset_token` = NULL,
    `reset_token_expiry_date` = NULL,
    `verification_token` = NULL,
    `verification_token_expiry_date` = NULL;

ALTER TABLE `users` DROP COLUMN `reset_token`;
ALTER TABLE `users` DROP COLUMN `verification_token`;
