package com.luxferre.chroniqo.service.security;

import com.luxferre.chroniqo.api.dto.DeviceResponse;
import com.luxferre.chroniqo.model.User;
import com.luxferre.chroniqo.util.RememberMeCookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Device management for the authenticated user: listing remembered devices
 * and revoking them, all while keeping the device that performs the action
 * logged in.
 *
 * <p>"Other devices" covers both the persistent remember-me tokens (the
 * cookie stays valid otherwise) and the active HTTP sessions (an attacker
 * with a stolen session cookie loses access immediately).
 *
 * @author Luxferre86
 * @since 23.12.2026
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class DeviceSessionManager {

    private final RememberMeTokenService tokenService;
    private final ActiveSessionRegistry sessionRegistry;

    /**
     * Lists the remember-me devices of the user, newest first. The device
     * whose remember-me cookie is present in the request is flagged current.
     *
     * @param user    the authenticated user
     * @param request the current request, used to detect the current device
     * @return the device list
     */
    public List<DeviceResponse> listDevices(User user, HttpServletRequest request) {
        String currentSeries = RememberMeCookie.extractSeries(request);
        return tokenService.listForUser(user.getEmail()).stream()
                .map(token -> DeviceResponse.of(token, token.getSeries().equals(currentSeries)))
                .toList();
    }

    /**
     * Revokes all devices of the user except the one performing the request:
     * all remember-me tokens except the presented series are deleted and all
     * HTTP sessions except the current one are invalidated. Used by "log out
     * everywhere" and by the password change.
     *
     * @param user    the authenticated user
     * @param request the current request, identifying the device to keep
     */
    @Transactional
    public void revokeOtherDevices(User user, HttpServletRequest request) {
        String currentSeries = RememberMeCookie.extractSeries(request);
        tokenService.deleteAllForUserExcept(user.getEmail(), currentSeries);
        String currentSessionId = currentSessionId(request);
        sessionRegistry.invalidateOthers(user.getEmail(), currentSessionId);
        log.info("Other devices revoked for user: {}", user.getEmail());
    }

    /**
     * Revokes every device of the user: all remember-me tokens are deleted
     * and all HTTP sessions are invalidated. Used when the password is reset
     * (no device can be trusted afterwards) and when the account is deleted.
     *
     * @param user the user whose devices are all revoked
     */
    @Transactional
    public void revokeAll(User user) {
        tokenService.deleteAllForUser(user.getEmail());
        sessionRegistry.invalidateAll(user.getEmail());
        log.info("All devices revoked for user: {}", user.getEmail());
    }

    private String currentSessionId(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        HttpSession session = request.getSession(false);
        return session == null ? null : session.getId();
    }
}
