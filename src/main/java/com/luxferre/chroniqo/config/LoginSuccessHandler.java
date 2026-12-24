package com.luxferre.chroniqo.config;

import com.luxferre.chroniqo.service.security.TotpPendingLoginStore;
import com.luxferre.chroniqo.service.user.UserService;
import com.luxferre.chroniqo.util.TotpPendingCookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;

/**
 * Post-login success handler that records the current timestamp as the
 * user's last-login time immediately after a successful form-based login.
 *
 * <p>The login is performed by the single-page application via
 * {@code POST /api/auth/login}; the handler therefore answers with
 * {@code 204 No Content} instead of redirecting, and the client fetches the
 * user profile afterwards.
 *
 * <p>For users with two-factor authentication (AUTH-2) the password step alone
 * must not establish a session: the security filter has already persisted the
 * authenticated context into the session when this handler runs, so the
 * handler invalidates that session again and answers with {@code 202} plus a
 * short-lived pending cookie. The session is only established after a valid
 * TOTP or recovery code via {@code POST /api/auth/2fa/verify}.
 *
 * @author Luxferre86
 * @since 27.02.2026
 */
@RequiredArgsConstructor
@Slf4j
public class LoginSuccessHandler implements AuthenticationSuccessHandler {

    private static final String TOTP_REQUIRED_BODY =
            "{\"status\":202,\"title\":\"Accepted\",\"code\":\"TOTP_REQUIRED\","
                    + "\"detail\":\"Two-factor authentication is enabled for this account.\"}";

    /**
     * The form parameter that requests a remember-me cookie; it must match the
     * parameter name the remember-me services evaluate.
     */
    private static final String REMEMBER_ME_PARAMETER = "remember-me";

    private final UserService userService;
    private final TotpPendingLoginStore totpPendingLoginStore;
    private final AppProperties appProperties;

    /**
     * Invoked after a successful form login. Users with two-factor
     * authentication receive {@code 202 Accepted} with a pending cookie and
     * no session; everyone else gets the recorded last-login timestamp and
     * {@code 204 No Content}.
     *
     * @param request        the current HTTP request
     * @param response       the current HTTP response
     * @param authentication the established authentication
     */
    @Override
    public void onAuthenticationSuccess(@NonNull HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
        if (userService.isTwoFactorEnabled(authentication.getName())) {
            requireSecondFactor(request, response, authentication);
            return;
        }
        userService.updateLastLogin(authentication.getName());
        response.setStatus(HttpStatus.NO_CONTENT.value());
        log.info("User login successful");
    }

    /**
     * Drops the authenticated session the filter already persisted and issues
     * the pending cookie, so a stolen password alone cannot reach any
     * authenticated endpoint.
     */
    private void requireSecondFactor(HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
        SecurityContextHolder.clearContext();
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }

        boolean rememberMe = "true".equals(request.getParameter(REMEMBER_ME_PARAMETER));
        String token = totpPendingLoginStore.create(authentication.getName(), rememberMe);
        TotpPendingCookie.set(response, token, appProperties.getTotp().isSecureCookie());

        response.setStatus(HttpStatus.ACCEPTED.value());
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        try {
            response.getWriter().write(TOTP_REQUIRED_BODY);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Failed to write two-factor challenge response", e);
        }
        log.info("User login successful, two-factor verification required");
    }
}
