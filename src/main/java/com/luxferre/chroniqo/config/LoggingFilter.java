package com.luxferre.chroniqo.config;

import com.luxferre.chroniqo.model.User;
import com.luxferre.chroniqo.service.security.ActiveSessionRegistry;
import com.luxferre.chroniqo.service.user.UserService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.slf4j.MDC;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Filter to add the current user ID to MDC for logging purposes.
 * This ensures every log entry includes the active user context.
 *
 * <p>It also keeps the {@link ActiveSessionRegistry} up to date: for every
 * authenticated request the current session is registered for the user, so
 * that server-side session invalidation (password change, log out everywhere)
 * can reach it. Registration is best-effort and never fails the request.
 */
@Slf4j
@RequiredArgsConstructor
public class LoggingFilter extends OncePerRequestFilter {

    private final UserService userService;
    private final ActiveSessionRegistry sessionRegistry;

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response, @NonNull FilterChain filterChain)
            throws ServletException, IOException {
        try {
            try {
                User user = userService.getCurrentUser();
                MDC.put("userId", user.getId());
                sessionRegistry.touch(user.getEmail(), request.getSession(false));
            } catch (Exception e) {
                MDC.put("userId", "anonymous");
            }
            filterChain.doFilter(request, response);
        } finally {
            MDC.clear();
        }
    }
}
