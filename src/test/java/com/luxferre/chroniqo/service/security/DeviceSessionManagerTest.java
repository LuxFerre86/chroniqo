package com.luxferre.chroniqo.service.security;

import com.luxferre.chroniqo.api.dto.DeviceResponse;
import com.luxferre.chroniqo.model.RememberMeToken;
import com.luxferre.chroniqo.model.User;
import com.luxferre.chroniqo.util.LoggingTestUtils;
import ch.qos.logback.classic.Level;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DeviceSessionManagerTest {

    private static final String EMAIL = "user@example.com";

    @InjectMocks
    private DeviceSessionManager manager;

    @Mock
    private RememberMeTokenService tokenService;

    @Mock
    private ActiveSessionRegistry sessionRegistry;

    private LoggingTestUtils logs;

    @BeforeEach
    void setUpLogs() {
        logs = LoggingTestUtils.captureLogsFor(DeviceSessionManager.class);
    }

    @AfterEach
    void tearDownLogs() {
        logs.stop();
    }

    @Test
    void listDevices_mapsTokensAndMarksTheCurrentDevice() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new jakarta.servlet.http.Cookie("remember-me",
                java.util.Base64.getEncoder().withoutPadding()
                        .encodeToString("series-1:token-1".getBytes())));
        when(tokenService.listForUser(EMAIL)).thenReturn(List.of(
                token("series-1", "Chrome · Windows", LocalDateTime.of(2026, 12, 23, 10, 15)),
                token("series-2", null, LocalDateTime.of(2026, 12, 20, 8, 0))));
        User user = user();

        List<DeviceResponse> devices = manager.listDevices(user, request);

        assertThat(devices).hasSize(2);
        assertThat(devices.get(0).id()).isEqualTo("series-1");
        assertThat(devices.get(0).label()).isEqualTo("Chrome · Windows");
        assertThat(devices.get(0).lastUsedAt()).isEqualTo(LocalDateTime.of(2026, 12, 23, 10, 15));
        assertThat(devices.get(0).current()).isTrue();
        assertThat(devices.get(1).id()).isEqualTo("series-2");
        assertThat(devices.get(1).current()).isFalse();
    }

    @Test
    void listDevices_withoutCookieFlagsNoCurrentDevice() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        when(tokenService.listForUser(EMAIL)).thenReturn(List.of(
                token("series-1", "Chrome · Windows", LocalDateTime.now())));
        User user = user();

        List<DeviceResponse> devices = manager.listDevices(user, request);

        assertThat(devices).hasSize(1);
        assertThat(devices.get(0).current()).isFalse();
    }

    @Test
    void revokeOtherDevices_keepsTheCurrentDevice() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new jakarta.servlet.http.Cookie("remember-me",
                java.util.Base64.getEncoder().withoutPadding()
                        .encodeToString("series-1:token-1".getBytes())));
        request.setSession(new org.springframework.mock.web.MockHttpSession());
        User user = user();

        manager.revokeOtherDevices(user, request);

        verify(tokenService).deleteAllForUserExcept(EMAIL, "series-1");
        verify(sessionRegistry).invalidateOthers(eq(EMAIL), eq(request.getSession(false).getId()));
        logs.assertContains(Level.INFO, "Other devices revoked for user: " + EMAIL);
    }

    @Test
    void revokeOtherDevices_withoutRequestDetails_revokesEverything() {
        User user = user();

        manager.revokeOtherDevices(user, new MockHttpServletRequest());

        verify(tokenService).deleteAllForUserExcept(EMAIL, null);
        verify(sessionRegistry).invalidateOthers(EMAIL, null);
    }

    @Test
    void revokeAll_deletesAllTokensAndInvalidatesAllSessions() {
        User user = user();

        manager.revokeAll(user);

        verify(tokenService).deleteAllForUser(EMAIL);
        verify(sessionRegistry).invalidateAll(EMAIL);
        logs.assertContains(Level.INFO, "All devices revoked for user: " + EMAIL);
    }

    @Test
    void listDevices_doesNotTouchTheSessionRegistry() {
        when(tokenService.listForUser(EMAIL)).thenReturn(List.of());

        manager.listDevices(user(), new MockHttpServletRequest());

        verifyNoInteractions(sessionRegistry);
        verify(tokenService, org.mockito.Mockito.never()).deleteAllForUser(anyString());
    }

    private User user() {
        User user = new User();
        user.setId("user-id");
        user.setEmail(EMAIL);
        return user;
    }

    private RememberMeToken token(String series, String label, LocalDateTime lastUsed) {
        RememberMeToken token = new RememberMeToken();
        token.setSeries(series);
        token.setUsername(EMAIL);
        token.setTokenHash("hash");
        token.setDeviceLabel(label);
        token.setLastUsed(lastUsed);
        return token;
    }
}
