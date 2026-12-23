package com.luxferre.chroniqo.util;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * Reading of the persistent remember-me cookie, whose value is the Base64
 * encoding of {@code series:token}.
 *
 * <p>The remember-me services own the full encode/decode; this helper only
 * extracts the series identifier for server-side operations that need to know
 * which device a request comes from (device list, selective revocation) or
 * which series to remove on logout.
 *
 * @author Luxferre86
 * @since 23.12.2026
 */
public final class RememberMeCookie {

    private static final String COOKIE_NAME =
            org.springframework.security.web.authentication.rememberme.AbstractRememberMeServices.SPRING_SECURITY_REMEMBER_ME_COOKIE_KEY;

    private RememberMeCookie() {
    }

    /**
     * Extracts the series identifier from the request's remember-me cookie.
     *
     * @param request the current request
     * @return the series identifier, or {@code null} if the request carries no
     *         readable remember-me cookie
     */
    public static String extractSeries(HttpServletRequest request) {
        if (request == null || request.getCookies() == null) {
            return null;
        }
        String value = null;
        for (Cookie cookie : request.getCookies()) {
            if (COOKIE_NAME.equals(cookie.getName())) {
                value = cookie.getValue();
                break;
            }
        }
        if (value == null || value.isBlank()) {
            return null;
        }
        // Restore the padding Spring's encoder stripped from the cookie value.
        String padded = value + "=".repeat((4 - value.length() % 4) % 4);
        String plain;
        try {
            plain = new String(Base64.getDecoder().decode(padded.getBytes(StandardCharsets.UTF_8)),
                    StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            // Not a Base64 value; the remember-me services will cancel the cookie.
            return null;
        }
        int separator = plain.indexOf(':');
        if (separator <= 0) {
            return null;
        }
        return URLDecoder.decode(plain.substring(0, separator), StandardCharsets.UTF_8);
    }
}
