package com.luxferre.chroniqo.service.security;

import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpSessionEvent;
import jakarta.servlet.http.HttpSessionListener;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks the active HTTP sessions per user so that sessions can be
 * invalidated server-side, e.g. when the password changes or when the user
 * logs out everywhere.
 *
 * <p>Registration happens lazily but continuously: {@code LoggingFilter}
 * calls {@link #touch(String, HttpSession)} for every authenticated request,
 * which covers form logins, remember-me auto-logins and the auto-login after
 * email verification without timing dependencies on session creation.
 * As an {@link HttpSessionListener} the registry is registered with the
 * servlet container by Spring Boot and removes sessions automatically when
 * they are destroyed (timeout or invalidation).
 *
 * <p>The registry holds in-memory {@link HttpSession} references and is only
 * meaningful for a single server instance — which matches the self-hosted
 * deployment model of this application.
 *
 * @author Luxferre86
 * @since 23.12.2026
 */
@Component
public class ActiveSessionRegistry implements HttpSessionListener {

    private final Map<String, Map<String, HttpSession>> sessionsByEmail = new ConcurrentHashMap<>();
    private final Map<String, String> emailBySessionId = new ConcurrentHashMap<>();

    /**
     * Ensures the session of an authenticated request is registered for the
     * user. Safe to call on every request; re-registrations are no-ops.
     *
     * @param email   the authenticated user's email, or {@code null} for
     *                anonymous requests
     * @param session the current HTTP session, or {@code null} if none exists
     */
    public void touch(String email, HttpSession session) {
        if (email == null || session == null) {
            return;
        }
        sessionsByEmail.computeIfAbsent(email, key -> new ConcurrentHashMap<>())
                .put(session.getId(), session);
        emailBySessionId.put(session.getId(), email);
    }

    /**
     * Removes a session from the registry, e.g. after it was destroyed.
     *
     * @param sessionId the destroyed session's id
     */
    public void unregister(String sessionId) {
        String email = emailBySessionId.remove(sessionId);
        if (email == null) {
            return;
        }
        Map<String, HttpSession> sessions = sessionsByEmail.get(email);
        if (sessions != null) {
            sessions.remove(sessionId);
            sessionsByEmail.remove(email, sessions);
        }
    }

    /**
     * Invalidates all registered sessions of a user except the given one, so
     * that the device performing the revocation stays logged in.
     *
     * @param email            the user whose other sessions are invalidated
     * @param currentSessionId the session to keep, or {@code null} to
     *                         invalidate every session
     */
    public void invalidateOthers(String email, String currentSessionId) {
        for (Map.Entry<String, HttpSession> entry : registeredSessions(email).entrySet()) {
            if (entry.getKey().equals(currentSessionId)) {
                continue;
            }
            invalidate(entry.getKey(), entry.getValue());
        }
    }

    /**
     * Invalidates all registered sessions of a user.
     *
     * @param email the user whose sessions are invalidated
     */
    public void invalidateAll(String email) {
        registeredSessions(email).forEach(this::invalidate);
    }

    /**
     * Removes destroyed sessions (timeout or invalidation) from the registry.
     * Spring Boot registers the registry as a servlet session listener.
     *
     * @param event the session destroyed event
     */
    @Override
    public void sessionDestroyed(HttpSessionEvent event) {
        unregister(event.getSession().getId());
    }

    private Map<String, HttpSession> registeredSessions(String email) {
        Map<String, HttpSession> sessions = sessionsByEmail.get(email);
        return sessions == null ? Map.of() : sessions;
    }

    private void invalidate(String sessionId, HttpSession session) {
        try {
            session.invalidate();
        } catch (IllegalStateException e) {
            // Already invalidated elsewhere; only the registry entry is stale.
        } finally {
            unregister(sessionId);
        }
    }
}
