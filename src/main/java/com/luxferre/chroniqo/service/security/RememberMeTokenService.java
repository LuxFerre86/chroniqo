package com.luxferre.chroniqo.service.security;

import com.luxferre.chroniqo.model.RememberMeToken;
import com.luxferre.chroniqo.model.User;
import com.luxferre.chroniqo.repository.RememberMeTokenRepository;
import com.luxferre.chroniqo.repository.UserRepository;
import com.luxferre.chroniqo.util.AuthTokens;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Persistence of persistent remember-me tokens ("series") for
 * {@code PersistentDeviceRememberMeServices}.
 *
 * <p>Token values are received and returned as plaintext (they travel inside
 * the cookie) but are never stored: every write persists the SHA-256 hash
 * produced by {@link AuthTokens#sha256Hex(String)}, following the SEC-1
 * standard that applies to all authentication tokens. Comparisons happen
 * against the stored hash.
 *
 * @author Luxferre86
 * @since 23.12.2026
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class RememberMeTokenService {

    private final RememberMeTokenRepository repository;
    private final UserRepository userRepository;

    /**
     * Creates a new token row for a freshly issued remember-me cookie.
     *
     * @param username    the username (email) the token belongs to
     * @param series      the series identifier; stable across rotations
     * @param tokenValue  the plaintext token value; stored as SHA-256 hash only
     * @param deviceLabel human-readable device description, or {@code null}
     */
    @Transactional
    public void create(String username, String series, String tokenValue, String deviceLabel) {
        User user = userRepository.findByEmail(username)
                .orElseThrow(() -> new IllegalStateException(
                        "Cannot create remember-me token: unknown user " + username));
        RememberMeToken token = new RememberMeToken();
        token.setSeries(series);
        token.setUser(user);
        token.setUsername(username);
        token.setTokenHash(AuthTokens.sha256Hex(tokenValue));
        token.setDeviceLabel(deviceLabel);
        token.setLastUsed(LocalDateTime.now());
        repository.save(token);
    }

    /**
     * Returns the stored token of a series, or empty if the series is unknown.
     * The {@link RememberMeToken#getTokenHash() token hash} it carries must be
     * compared against {@link AuthTokens#sha256Hex(String)} of the presented
     * token value, never against the plaintext.
     *
     * @param series the series identifier from the cookie
     * @return the stored token, or empty
     */
    public Optional<RememberMeToken> findBySeries(String series) {
        return repository.findBySeries(series);
    }

    /**
     * Checks a presented token value against the stored hash of a series.
     *
     * @param token       the stored token of the series
     * @param tokenValue  the plaintext token value presented in the cookie
     * @return {@code true} if the presented value matches the stored token
     */
    public boolean matches(RememberMeToken token, String tokenValue) {
        String presentedHash = AuthTokens.sha256Hex(tokenValue);
        return presentedHash != null && presentedHash.equals(token.getTokenHash());
    }

    /**
     * Rotates the token of a series after a successful cookie auto-login,
     * storing the hash of the new value and refreshing {@code lastUsed}.
     *
     * @param series       the series identifier; unchanged
     * @param newTokenValue the new plaintext token value for the next cookie
     */
    @Transactional
    public void rotate(String series, String newTokenValue) {
        repository.findBySeries(series).ifPresent(token -> {
            token.setTokenHash(AuthTokens.sha256Hex(newTokenValue));
            token.setLastUsed(LocalDateTime.now());
            repository.save(token);
        });
    }

    /**
     * Deletes the token of a single series, e.g. when that device logs out.
     *
     * @param series the series identifier
     */
    @Transactional
    public void deleteBySeries(String series) {
        repository.findBySeries(series).ifPresent(token -> {
            repository.delete(token);
            log.info("Remember-me token removed for series of user: {}", token.getUsername());
        });
    }

    /**
     * Deletes all remember-me tokens of a user, e.g. after a password reset.
     *
     * @param username the username (email) whose tokens are removed
     */
    @Transactional
    public void deleteAllForUser(String username) {
        repository.deleteByUsername(username);
        log.info("All remember-me tokens removed for user: {}", username);
    }

    /**
     * Deletes all remember-me tokens of a user except the given series, which
     * stays valid so the device that triggered the revocation remains logged
     * in.
     *
     * @param username    the username (email) whose tokens are removed
     * @param keptSeries  the series identifier to keep, or {@code null} to
     *                    remove everything
     */
    @Transactional
    public void deleteAllForUserExcept(String username, String keptSeries) {
        if (keptSeries == null) {
            repository.deleteByUsername(username);
            log.info("All remember-me tokens removed for user: {}", username);
            return;
        }
        repository.deleteByUsernameAndSeriesNot(username, keptSeries);
        log.info("Remember-me tokens of other devices removed for user: {}", username);
    }

    /**
     * Lists the tokens of a user, newest first, for the device list.
     *
     * @param username the username (email)
     * @return the stored tokens ordered by {@code lastUsed}, newest first
     */
    public List<RememberMeToken> listForUser(String username) {
        return repository.findByUsernameOrderByLastUsedDesc(username);
    }

    /**
     * Deletes all tokens that have not been used since the given point in
     * time. The remember-me services deny authentication for expired tokens;
     * this only removes the obsolete rows.
     *
     * @param cutoff tokens with {@code lastUsed} before this moment are removed
     * @return the number of removed rows
     */
    @Transactional
    public long deleteExpiredBefore(LocalDateTime cutoff) {
        long removed = repository.deleteByLastUsedBefore(cutoff);
        if (removed > 0) {
            log.info("Expired remember-me tokens removed: {}", removed);
        }
        return removed;
    }
}
