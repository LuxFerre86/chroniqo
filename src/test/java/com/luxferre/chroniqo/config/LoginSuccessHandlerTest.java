package com.luxferre.chroniqo.config;

import com.luxferre.chroniqo.service.security.TotpPendingLoginStore;
import com.luxferre.chroniqo.service.user.UserService;
import com.luxferre.chroniqo.util.LoggingTestUtils;
import ch.qos.logback.classic.Level;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;

import java.io.IOException;
import java.io.PrintWriter;

import static org.mockito.Mockito.*;

/**
 * Tests the login success handler's split between the plain login (204, last
 * login recorded) and the two-factor branch (202, pending state, no session).
 */
@ExtendWith(MockitoExtension.class)
class LoginSuccessHandlerTest {

    @Mock
    private UserService userService;

    @Mock
    private TotpPendingLoginStore totpPendingLoginStore;

    @Mock
    private HttpServletRequest request;

    @Mock
    private HttpServletResponse response;

    @Mock
    private Authentication authentication;

    private LoginSuccessHandler handler;
    private LoggingTestUtils logs;

    @BeforeEach
    void setUp() {
        handler = new LoginSuccessHandler(userService, totpPendingLoginStore, new AppProperties());
        logs = LoggingTestUtils.captureLogsFor(LoginSuccessHandler.class);
    }

    @AfterEach
    void tearDown() {
        logs.stop();
    }

    @Test
    void onAuthenticationSuccess_delegatesUpdateLastLoginToUserService() throws IOException, ServletException {
        when(authentication.getName()).thenReturn("user@example.com");

        handler.onAuthenticationSuccess(request, response, authentication);

        verify(userService).updateLastLogin("user@example.com");
    }

    @Test
    void onAuthenticationSuccess_usesAuthenticationNameAsEmailIdentifier() throws IOException, ServletException {
        when(authentication.getName()).thenReturn("other@example.com");

        handler.onAuthenticationSuccess(request, response, authentication);

        verify(userService).updateLastLogin("other@example.com");
        verify(userService, never()).updateLastLogin("user@example.com");
    }

    @Test
    void onAuthenticationSuccess_logsSuccessfulAuthentication() throws IOException, ServletException {
        when(authentication.getName()).thenReturn("test@example.com");

        handler.onAuthenticationSuccess(request, response, authentication);

        logs.assertContains(Level.INFO, "User login successful");
    }

    @Test
    void onAuthenticationSuccess_respondsWithNoContent() throws IOException, ServletException {
        when(authentication.getName()).thenReturn("test@example.com");

        handler.onAuthenticationSuccess(request, response, authentication);

        verify(response).setStatus(HttpServletResponse.SC_NO_CONTENT);
    }

    @Test
    void onAuthenticationSuccess_withTwoFactorEnabled_respondsWithAcceptedAndNoSession() throws IOException {
        when(authentication.getName()).thenReturn("2fa@example.com");
        when(userService.isTwoFactorEnabled("2fa@example.com")).thenReturn(true);
        when(request.getParameter("remember-me")).thenReturn("true");
        when(totpPendingLoginStore.create("2fa@example.com", true)).thenReturn("pending-token");
        when(response.getWriter()).thenReturn(mock(PrintWriter.class));

        handler.onAuthenticationSuccess(request, response, authentication);

        verify(response).setStatus(HttpServletResponse.SC_ACCEPTED);
        verify(request).getSession(false);
        verify(totpPendingLoginStore).create("2fa@example.com", true);
        verify(userService, never()).updateLastLogin(any());
    }
}
