package com.luxferre.chroniqo.service.security;

import com.luxferre.chroniqo.util.AuthTokens;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory store for logins that have passed the password step but still owe
 * the second factor (AUTH-2).
 *
 * <p>The store keeps only the SHA-256 hash of the pending token, together with
 * the user, the remember-me wish and a small attempt counter. A pending login
 * expires after {@value #VALIDITY_MINUTES} minutes; after
 * {@value #MAX_ATTEMPTS} wrong codes it is dropped, so the user has to repeat
 * the full login. Restarting the application drops all pending logins —
 * acceptable for a self-hosted instance and preferable to a signed cookie,
 * which could not be revoked one-sidedly.
 *
 * @author Luxferre86
 * @since 23.12.2026
 */
@Component
public class TotpPendingLoginStore {

    static final int VALIDITY_MINUTES = 5;
    static final int MAX_ATTEMPTS = 5;

    /**
     * A login waiting for the second factor.
     *
     * @param email      the user (identified by email) who passed the password step
     * @param rememberMe whether the login form had "stay logged in" checked
     * @param expiresAt  when the pending login expires
     * @param attempts   how many wrong codes have been entered
     */
    record PendingLogin(String email, boolean rememberMe, Instant expiresAt, int attempts) {

        static PendingLogin create(String email, boolean rememberMe) {
            return new PendingLogin(email, rememberMe, Instant.now().plus(Duration.ofMinutes(VALIDITY_MINUTES)), 0);
        }

        /**
         * Returns a copy with the failed-attempt counter incremented by one.
         */
        PendingLogin withAttempt() {
            return new PendingLogin(email, rememberMe, expiresAt, attempts + 1);
        }

        /**
         * Returns whether the pending login's validity has run out.
         */
        boolean isExpired() {
            return expiresAt.isBefore(Instant.now());
        }

        /**
         * Returns whether the allowed number of wrong codes is exhausted.
         */
        boolean isExhausted() {
            return attempts >= MAX_ATTEMPTS;
        }
    }

    private final Map<String, PendingLogin> pendingByTokenHash = new ConcurrentHashMap<>();

    /**
     * Registers a pending login and returns the raw token for the cookie.
     * Expired entries are purged on the way.
     *
     * @param userId     the user who passed the password step
     * @param rememberMe the remembered "stay logged in" wish
     * @return the plaintext token to deliver via the pending cookie
     */
    public String create(String userId, boolean rememberMe) {
        purgeExpired();
        String token = AuthTokens.newToken();
        pendingByTokenHash.put(AuthTokens.sha256Hex(token), PendingLogin.create(userId, rememberMe));
        return token;
    }

    /**
     * Looks up a valid pending login by the raw cookie token. Expired entries
     * are treated as absent.
     *
     * @param token the raw token from the pending cookie
     * @return the pending login, or empty if unknown or expired
     */
    public Optional<PendingLogin> find(String token) {
        String hash = AuthTokens.sha256Hex(token);
        if (hash == null) {
            return Optional.empty();
        }
        PendingLogin pending = pendingByTokenHash.get(hash);
        if (pending == null || pending.isExpired()) {
            return Optional.empty();
        }
        return Optional.of(pending);
    }

    /**
     * Records a wrong code for a pending login.
     *
     * @param token the raw token from the pending cookie
     * @return {@code true} if the pending login was dropped because the
     *         attempt limit was reached; the user must log in again
     */
    public boolean recordFailure(String token) {
        String hash = AuthTokens.sha256Hex(token);
        if (hash == null) {
            return true;
        }
        PendingLogin updated = pendingByTokenHash.compute(hash, (key, existing) ->
                existing == null ? null : existing.withAttempt());
        if (updated != null && updated.isExhausted()) {
            pendingByTokenHash.remove(hash);
            return true;
        }
        return updated == null;
    }

    /**
     * Removes a pending login after a successful verification (one-time use).
     *
     * @param token the raw token from the pending cookie
     */
    public void consume(String token) {
        String hash = AuthTokens.sha256Hex(token);
        if (hash != null) {
            pendingByTokenHash.remove(hash);
        }
    }

    /**
     * Removes expired pending logins so the map cannot grow unbounded.
     */
    private void purgeExpired() {
        pendingByTokenHash.values().removeIf(PendingLogin::isExpired);
    }
}
