package com.luxferre.chroniqo.config;

import com.luxferre.chroniqo.model.RememberMeToken;
import com.luxferre.chroniqo.service.security.RememberMeTokenService;
import com.luxferre.chroniqo.service.user.UserService;
import com.luxferre.chroniqo.util.DeviceLabel;
import com.luxferre.chroniqo.util.RememberMeCookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.authentication.rememberme.InMemoryTokenRepositoryImpl;
import org.springframework.security.web.authentication.rememberme.InvalidCookieException;
import org.springframework.security.web.authentication.rememberme.PersistentTokenBasedRememberMeServices;
import org.springframework.security.web.authentication.rememberme.RememberMeAuthenticationException;

import java.time.LocalDateTime;

/**
 * Persistent, database-backed remember-me services storing one token row per
 * remembered device ("series"), served by {@link RememberMeTokenService}.
 *
 * <p>Compared to the former stateless signed cookie, the tokens are now
 * revocable per device and theft-detectable: each cookie use rotates the
 * token value, so a stolen copy fails on the next use and triggers the
 * removal of every token of the affected user (series theft). Token values
 * are stored only as SHA-256 hashes, following the SEC-1 standard.
 *
 * <p>The parent's {@code PersistentTokenRepository} is unused because
 * {@link #onLoginSuccess}, {@link #processAutoLoginCookie} and {@link #logout}
 * are all overridden; the in-memory placeholder merely satisfies the
 * constructor contract.
 *
 * @author Luxferre86
 * @since 23.12.2026
 */
@Slf4j
public class PersistentDeviceRememberMeServices extends PersistentTokenBasedRememberMeServices {

    private final UserService userService;
    private final RememberMeTokenService tokenService;

    public PersistentDeviceRememberMeServices(String key, UserDetailsService userDetailsService,
                                              UserService userService, RememberMeTokenService tokenService) {
        super(key, userDetailsService, new InMemoryTokenRepositoryImpl());
        this.userService = userService;
        this.tokenService = tokenService;
    }

    /**
     * Request attribute that marks a login as having passed the second factor
     * (AUTH-2). Set by {@code TwoFactorLoginService} right before issuing the
     * remember-me cookie; without it {@link #onLoginSuccess} defers issuance.
     */
    public static final String SECOND_FACTOR_VERIFIED_ATTRIBUTE = "chroniqo.totp.secondFactorVerified";

    /**
     * Creates a new device token ("series") and issues the corresponding
     * cookie. The device label is derived from the login request's User-Agent
     * so the settings page can show a recognizable device list.
     *
     * <p>For users with two-factor authentication (AUTH-2) no cookie is issued
     * at the password step: the second factor is still outstanding there, and
     * a remember-me cookie must never be able to bypass it. The cookie is
     * issued only after a valid code was verified, marked by the
     * {@link #SECOND_FACTOR_VERIFIED_ATTRIBUTE} request attribute.
     *
     * @param request                  the current HTTP request
     * @param response                 the current response
     * @param successfulAuthentication the established authentication
     */
    @Override
    protected void onLoginSuccess(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                  @NonNull Authentication successfulAuthentication) {
        if (!Boolean.TRUE.equals(request.getAttribute(SECOND_FACTOR_VERIFIED_ATTRIBUTE))
                && userService.isTwoFactorEnabled(successfulAuthentication.getName())) {
            log.info("Remember-me cookie deferred until two-factor verification succeeds");
            return;
        }
        String username = successfulAuthentication.getName();
        String series = generateSeriesData();
        String tokenValue = generateTokenData();
        try {
            tokenService.create(username, series, tokenValue, DeviceLabel.from(request.getHeader("User-Agent")));
            setCookie(new String[]{series, tokenValue}, getTokenValiditySeconds(), request, response);
        } catch (Exception ex) {
            log.debug("Failed to save persistent token for user '{}', series '{}'", username, series, ex);
        }
        userService.updateLastLogin(username);
        log.info("Remember-me authentication successful");
    }

    /**
     * Validates the presented cookie against the stored token hash, rotates
     * the token value and issues a fresh cookie. A mismatching token for an
     * existing series is treated as a stolen cookie: all tokens of the user
     * are removed and the cookie is cancelled, forcing re-authentication
     * everywhere.
     *
     * @param cookieTokens the decoded series and token values
     * @param request      the current request
     * @param response     the current response
     * @return the user details of the remembered user
     * @throws RememberMeAuthenticationException if the series is unknown, the
     *         token does not match (theft), the token has expired, or the
     *         rotation failed
     * @throws InvalidCookieException if the cookie doesn't have two tokens
     */
    @Override
    protected UserDetails processAutoLoginCookie(String[] cookieTokens, @NonNull HttpServletRequest request,
                                                 @NonNull HttpServletResponse response) {
        if (cookieTokens.length != 2) {
            throw new InvalidCookieException("Cookie must contain two tokens, but contained " + cookieTokens.length);
        }
        String presentedSeries = cookieTokens[0];
        String presentedToken = cookieTokens[1];
        RememberMeToken token = tokenService.findBySeries(presentedSeries)
                .orElseThrow(() -> new RememberMeAuthenticationException(
                        "No persistent token found for series id: " + presentedSeries));

        if (!tokenService.matches(token, presentedToken)) {
            // The token value rotates on every use, so a valid token can never
            // be presented twice: this is a stolen or replayed cookie. Revoke
            // every device of the user, including the attacker's copy.
            tokenService.deleteAllForUser(token.getUsername());
            cancelCookie(request, response);
            log.warn("Remember-me cookie theft detected for user {}; all devices revoked", token.getUsername());
            throw new RememberMeAuthenticationException(
                    "Invalid remember-me token (series/token) mismatch. Implies previous cookie theft attack.");
        }

        if (token.getLastUsed().isBefore(LocalDateTime.now().minusSeconds(getTokenValiditySeconds()))) {
            throw new RememberMeAuthenticationException("Remember-me login has expired");
        }

        String newTokenValue = generateTokenData();
        try {
            tokenService.rotate(token.getSeries(), newTokenValue);
            setCookie(new String[]{token.getSeries(), newTokenValue}, getTokenValiditySeconds(), request, response);
        } catch (Exception ex) {
            log.debug("Failed to update token for user '{}', series '{}'", token.getUsername(), token.getSeries(), ex);
            throw new RememberMeAuthenticationException("Autologin failed due to data access problem");
        }
        return getUserDetailsService().loadUserByUsername(token.getUsername());
    }

    /**
     * Cancels the cookie and removes the token of the series presented in the
     * request — but only when it belongs to the authenticated user. Unlike
     * the parent implementation — which removes all tokens of the user —
     * other devices keep their "stay logged in", as required by the device
     * list.
     *
     * @param request        the current request
     * @param response       the current response
     * @param authentication the authentication of the logging-out user
     */
    @Override
    public void logout(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                       @Nullable Authentication authentication) {
        super.logout(request, response, authentication);
        if (authentication == null) {
            return;
        }
        String series = RememberMeCookie.extractSeries(request);
        if (series == null) {
            return;
        }
        tokenService.findBySeries(series)
                .filter(token -> token.getUsername().equals(authentication.getName()))
                .ifPresent(token -> tokenService.deleteBySeries(series));
    }
}
