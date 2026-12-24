package com.luxferre.chroniqo.service.security;

import com.luxferre.chroniqo.config.AppProperties;
import com.luxferre.chroniqo.config.DefaultUserDetailsService;
import com.luxferre.chroniqo.config.PersistentDeviceRememberMeServices;
import com.luxferre.chroniqo.i18n.Messages;
import com.luxferre.chroniqo.model.User;
import com.luxferre.chroniqo.repository.UserRepository;
import com.luxferre.chroniqo.service.user.LoginAttemptService;
import com.luxferre.chroniqo.service.user.UserService;
import com.luxferre.chroniqo.util.TotpPendingCookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Service;

/**
 * Completes a two-factor login (AUTH-2): exchanges the pending cookie plus a
 * valid TOTP or recovery code for an authenticated session.
 *
 * <p>Wrong codes feed the same brute-force protection as wrong passwords
 * ({@link LoginAttemptService}, five attempts then a 15-minute lock). After
 * {@value TotpPendingLoginStore#MAX_ATTEMPTS} wrong codes within the pending
 * window the pending login is dropped, so a fresh full login is required.
 *
 * <p>The remember-me cookie is issued here — and only here for 2FA users — so
 * a stolen password can never bypass the second factor via "stay logged in".
 * A session that was restored from a remember-me cookie is trusted without a
 * new prompt, consistent with the device-trust model of SEC-3.
 *
 * @author Luxferre86
 * @since 23.12.2026
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class TwoFactorLoginService {

    /**
     * The form parameter that requests a remember-me cookie; it must match the
     * parameter name the remember-me services evaluate.
     */
    private static final String REMEMBER_ME_PARAMETER = "remember-me";

    private final TotpPendingLoginStore pendingStore;
    private final TotpService totpService;
    private final UserRepository userRepository;
    private final DefaultUserDetailsService userDetailsService;
    private final PersistentDeviceRememberMeServices rememberMeServices;
    private final UserService userService;
    private final LoginAttemptService loginAttemptService;
    private final AppProperties appProperties;

    /**
     * Verifies the second factor for the pending login of the current request
     * and, on success, establishes the authenticated session.
     *
     * @param request  the verify request carrying the pending cookie
     * @param response the verify response
     * @param code     the TOTP or recovery code entered by the user
     * @throws TotpPendingExpiredException if the pending login is unknown,
     *         expired, was consumed or was dropped after too many wrong codes
     * @throws TotpCodeInvalidException    if the code is wrong
     */
    public void verifyAndEstablishSession(HttpServletRequest request, HttpServletResponse response, String code) {
        String token = TotpPendingCookie.read(request);
        TotpPendingLoginStore.PendingLogin pending = token == null
                ? null
                : pendingStore.find(token).orElse(null);
        if (pending == null) {
            TotpPendingCookie.clear(response, appProperties.getTotp().isSecureCookie());
            throw new TotpPendingExpiredException(Messages.get("error.totp.pendingExpired"));
        }

        User user = userRepository.findByEmail(pending.email()).orElse(null);
        if (user == null) {
            pendingStore.consume(token);
            TotpPendingCookie.clear(response, appProperties.getTotp().isSecureCookie());
            throw new TotpPendingExpiredException(Messages.get("error.totp.pendingExpired"));
        }

        if (user.isAccountLocked() || !user.isEnabled() || !totpService.verifyCode(user, code)) {
            loginAttemptService.recordFailure(user.getEmail());
            TotpPendingCookie.clear(response, appProperties.getTotp().isSecureCookie());
            if (pendingStore.recordFailure(token)) {
                log.warn("Pending two-factor login dropped for user {} after repeated wrong codes", user.getId());
                throw new TotpPendingExpiredException(Messages.get("error.totp.pendingExpired"));
            }
            throw new TotpCodeInvalidException(Messages.get("error.totp.invalidCode"));
        }

        loginAttemptService.recordSuccess(user.getEmail());
        pendingStore.consume(token);
        establishSession(request, response, user, pending.rememberMe());
        TotpPendingCookie.clear(response, appProperties.getTotp().isSecureCookie());
        log.info("Two-factor verification successful");
    }

    /**
     * Establishes the authenticated session and — when the login form asked
     * for it — the remember-me cookie, which is safe now because the second
     * factor has just been verified.
     */
    private void establishSession(HttpServletRequest request, HttpServletResponse response,
                                  User user, boolean rememberMe) {
        UserDetails userDetails = userDetailsService.loadUserByUsername(user.getEmail());
        UsernamePasswordAuthenticationToken authentication =
                UsernamePasswordAuthenticationToken.authenticated(
                        userDetails, null, userDetails.getAuthorities());
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);

        HttpSession session = request.getSession(true);
        if (!session.isNew()) {
            // Prevent session fixation: never keep a pre-existing session id after logging in.
            request.changeSessionId();
        }
        session.setAttribute(
                HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);

        if (rememberMe) {
            request.setAttribute(
                    PersistentDeviceRememberMeServices.SECOND_FACTOR_VERIFIED_ATTRIBUTE, Boolean.TRUE);
            rememberMeServices.loginSuccess(withRememberMeParameter(request), response, authentication);
        } else {
            userService.updateLastLogin(user.getEmail());
        }
    }

    /**
     * Wraps the request so the remember-me services see the {@code remember-me}
     * parameter that the login form carried; {@code loginSuccess} is final and
     * only issues a cookie when that parameter is present.
     */
    private HttpServletRequest withRememberMeParameter(HttpServletRequest request) {
        return new HttpServletRequestWrapper(request) {
            @Override
            public String getParameter(String name) {
                return REMEMBER_ME_PARAMETER.equals(name) ? "true" : super.getParameter(name);
            }
        };
    }
}
