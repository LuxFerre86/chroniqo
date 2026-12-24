package com.luxferre.chroniqo.util;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * The short-lived cookie carrying the pending two-factor login (AUTH-2). The
 * cookie value is a random token; the server keeps only its hash. It is
 * scoped to {@code /api/auth}, HttpOnly and expires with the pending state
 * (five minutes), so it is worthless once the second factor is settled or
 * dropped.
 *
 * @author Luxferre86
 * @since 23.12.2026
 */
public final class TotpPendingCookie {

    public static final String NAME = "TOTP_PENDING";
    private static final String PATH = "/api/auth";
    private static final String SAME_SITE_LAX = "Lax";

    private TotpPendingCookie() {
    }

    /**
     * Sets the pending-login cookie for a fresh token.
     *
     * @param request  the login request, used to decide the {@code Secure} flag
     * @param response the login response
     * @param token    the raw pending-login token
     */
    public static void set(HttpServletRequest request, HttpServletResponse response, String token) {
        Cookie cookie = new Cookie(NAME, token);
        cookie.setPath(PATH);
        cookie.setHttpOnly(true);
        cookie.setSecure(request.isSecure());
        cookie.setAttribute("SameSite", SAME_SITE_LAX);
        response.addCookie(cookie);
    }

    /**
     * Reads the raw pending-login token from the request, if present.
     *
     * @param request the verify request
     * @return the raw token, or {@code null} if the request carries no
     *         readable pending cookie
     */
    public static String read(HttpServletRequest request) {
        if (request == null || request.getCookies() == null) {
            return null;
        }
        for (Cookie cookie : request.getCookies()) {
            if (NAME.equals(cookie.getName()) && !cookie.getValue().isBlank()) {
                return cookie.getValue();
            }
        }
        return null;
    }

    /**
     * Clears the pending-login cookie after successful verification or expiry.
     *
     * @param response the verify response
     */
    public static void clear(HttpServletResponse response) {
        Cookie cookie = new Cookie(NAME, "");
        cookie.setPath(PATH);
        cookie.setHttpOnly(true);
        cookie.setMaxAge(0);
        cookie.setAttribute("SameSite", SAME_SITE_LAX);
        response.addCookie(cookie);
    }
}
