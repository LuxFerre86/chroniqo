package com.luxferre.chroniqo.config;

import com.luxferre.chroniqo.model.RememberMeToken;
import com.luxferre.chroniqo.service.security.RememberMeTokenService;
import com.luxferre.chroniqo.service.user.UserService;
import com.luxferre.chroniqo.util.AuthTokens;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetailsService;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PersistentDeviceRememberMeServicesTest {

    private static final String EMAIL = "user@example.com";

    @Mock
    private UserService userService;

    @Mock
    private RememberMeTokenService tokenService;

    @Mock
    private UserDetailsService userDetailsService;

    private PersistentDeviceRememberMeServices services;

    @BeforeEach
    void setUp() {
        services = new PersistentDeviceRememberMeServices("test-key", userDetailsService, userService, tokenService);
        services.setTokenValiditySeconds(30 * 24 * 3600);
    }

    // =========================================================================
    // onLoginSuccess
    // =========================================================================

    @Test
    void onLoginSuccess_createsTokenWithDeviceLabelAndIssuesCookie() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/126.0");
        MockHttpServletResponse response = new MockHttpServletResponse();
        Authentication authentication = authentication();

        services.onLoginSuccess(request, response, authentication);

        ArgumentCaptor<String> series = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> tokenValue = ArgumentCaptor.forClass(String.class);
        verify(tokenService).create(eq(EMAIL), series.capture(), tokenValue.capture(), eq("Chrome · Windows"));
        verify(userService).updateLastLogin(EMAIL);

        assertThat(decodeCookieParts(response)).containsExactly(series.getValue(), tokenValue.getValue());
    }

    @Test
    void onLoginSuccess_withoutUserAgent_storesNoLabel() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        Authentication authentication = authentication();

        services.onLoginSuccess(request, response, authentication);

        verify(tokenService).create(eq(EMAIL), anyString(), anyString(), eq(null));
    }

    @Test
    void onLoginSuccess_failingPersistence_doesNotIssueCookie() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        Authentication authentication = authentication();
        doThrow(new IllegalStateException("db down")).when(tokenService).create(any(), any(), any(), any());

        services.onLoginSuccess(request, response, authentication);

        assertThat(rememberMeCookie(response)).isNull();
    }

    // =========================================================================
    // autoLogin (processAutoLoginCookie)
    // =========================================================================

    @Test
    void autoLogin_validCookie_authenticatesAndRotatesToken() {
        RememberMeToken token = token("series-1", "token-1");
        when(tokenService.findBySeries("series-1")).thenReturn(Optional.of(token));
        when(tokenService.matches(token, "token-1")).thenReturn(true);
        when(userDetailsService.loadUserByUsername(EMAIL))
                .thenReturn(new org.springframework.security.core.userdetails.User(EMAIL, "pw",
                        java.util.List.of()));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie("remember-me", encodeCookieParts("series-1", "token-1")));
        MockHttpServletResponse response = new MockHttpServletResponse();

        Authentication result = services.autoLogin(request, response);

        assertThat(result).isNotNull();
        assertThat(result.getName()).isEqualTo(EMAIL);
        ArgumentCaptor<String> newToken = ArgumentCaptor.forClass(String.class);
        verify(tokenService).rotate(eq("series-1"), newToken.capture());
        assertThat(newToken.getValue()).isNotEqualTo("token-1");

        // The response carries the rotated cookie with the new token value.
        assertThat(decodeCookieParts(response)).containsExactly("series-1", newToken.getValue());
    }

    @Test
    void autoLogin_mismatchingToken_detectsTheftAndRevokesAllDevices() {
        RememberMeToken token = token("series-1", "token-1");
        when(tokenService.findBySeries("series-1")).thenReturn(Optional.of(token));
        when(tokenService.matches(token, "stolen-token")).thenReturn(false);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie("remember-me", encodeCookieParts("series-1", "stolen-token")));
        MockHttpServletResponse response = new MockHttpServletResponse();

        Authentication result = services.autoLogin(request, response);

        assertThat(result).isNull();
        verify(tokenService).deleteAllForUser(EMAIL);
        assertThat(cancelledCookie(response)).isTrue();
        verify(tokenService, never()).rotate(anyString(), anyString());
    }

    @Test
    void autoLogin_expiredToken_rejectsWithoutRevocation() {
        RememberMeToken token = token("series-1", "token-1");
        token.setLastUsed(LocalDateTime.now().minusDays(31));
        when(tokenService.findBySeries("series-1")).thenReturn(Optional.of(token));
        when(tokenService.matches(token, "token-1")).thenReturn(true);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie("remember-me", encodeCookieParts("series-1", "token-1")));
        MockHttpServletResponse response = new MockHttpServletResponse();

        Authentication result = services.autoLogin(request, response);

        assertThat(result).isNull();
        verify(tokenService, never()).rotate(anyString(), anyString());
        verify(tokenService, never()).deleteAllForUser(anyString());
        assertThat(cancelledCookie(response)).isTrue();
    }

    @Test
    void autoLogin_unknownSeries_rejects() {
        when(tokenService.findBySeries("unknown-series")).thenReturn(Optional.empty());
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie("remember-me", encodeCookieParts("unknown-series", "token-1")));
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThat(services.autoLogin(request, response)).isNull();
        verify(tokenService, never()).deleteAllForUser(anyString());
        verify(tokenService, never()).rotate(anyString(), anyString());
    }

    @Test
    void autoLogin_singleTokenCookie_isRejected() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie("remember-me", encodeCookieParts("only-series")));
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThat(services.autoLogin(request, response)).isNull();
        verifyNoTokenServiceWrites();
    }

    // =========================================================================
    // logout
    // =========================================================================

    @Test
    void logout_removesOnlyThePresentedSeries() {
        RememberMeToken token = token("series-1", "token-1");
        when(tokenService.findBySeries("series-1")).thenReturn(Optional.of(token));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie("remember-me", encodeCookieParts("series-1", "token-1")));
        MockHttpServletResponse response = new MockHttpServletResponse();
        Authentication authentication = authentication();

        services.logout(request, response, authentication);

        verify(tokenService).deleteBySeries("series-1");
        verify(tokenService, never()).deleteAllForUser(anyString());
        assertThat(cancelledCookie(response)).isTrue();
    }

    @Test
    void logout_doesNotTouchASeriesOfAnotherUser() {
        RememberMeToken foreignToken = token("series-1", "token-1");
        foreignToken.setUsername("other@example.com");
        when(tokenService.findBySeries("series-1")).thenReturn(Optional.of(foreignToken));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie("remember-me", encodeCookieParts("series-1", "token-1")));
        MockHttpServletResponse response = new MockHttpServletResponse();

        services.logout(request, response, authentication());

        verify(tokenService, never()).deleteBySeries(anyString());
        verify(tokenService, never()).deleteAllForUser(anyString());
    }

    @Test
    void logout_withoutCookie_cancelsCookieOnly() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        services.logout(request, response, authentication());

        verify(tokenService, never()).deleteBySeries(anyString());
        verify(tokenService, never()).deleteAllForUser(anyString());
        assertThat(cancelledCookie(response)).isTrue();
    }

    @Test
    void logout_withoutAuthentication_doesNotTouchTokens() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie("remember-me", encodeCookieParts("series-1", "token-1")));
        MockHttpServletResponse response = new MockHttpServletResponse();

        services.logout(request, response, null);

        verify(tokenService, never()).findBySeries(anyString());
        verify(tokenService, never()).deleteBySeries(anyString());
        assertThat(cancelledCookie(response)).isTrue();
    }

    // =========================================================================
    // helpers
    // =========================================================================

    private Authentication authentication() {
        Authentication authentication = org.mockito.Mockito.mock(Authentication.class);
        when(authentication.getName()).thenReturn(EMAIL);
        return authentication;
    }

    private RememberMeToken token(String series, String tokenValue) {
        RememberMeToken token = new RememberMeToken();
        token.setSeries(series);
        token.setUsername(EMAIL);
        token.setTokenHash(AuthTokens.sha256Hex(tokenValue));
        token.setLastUsed(LocalDateTime.now());
        return token;
    }

    private void verifyNoTokenServiceWrites() {
        verify(tokenService, never()).deleteAllForUser(anyString());
        verify(tokenService, never()).rotate(anyString(), anyString());
    }

    private String rememberMeCookie(MockHttpServletResponse response) {
        for (Cookie cookie : response.getCookies()) {
            if ("remember-me".equals(cookie.getName()) && cookie.getMaxAge() > 0) {
                return cookie.getValue();
            }
        }
        return null;
    }

    /** Mirrors {@code AbstractRememberMeServices.decodeCookie} for assertions. */
    private String[] decodeCookieParts(MockHttpServletResponse response) {
        String value = rememberMeCookie(response);
        assertThat(value).isNotNull();
        String padded = value + "=".repeat((4 - value.length() % 4) % 4);
        String plain = new String(Base64.getDecoder().decode(padded.getBytes(StandardCharsets.UTF_8)),
                StandardCharsets.UTF_8);
        return java.util.Arrays.stream(plain.split(":", -1))
                .map(part -> java.net.URLDecoder.decode(part, StandardCharsets.UTF_8))
                .toArray(String[]::new);
    }

    private boolean cancelledCookie(MockHttpServletResponse response) {
        for (Cookie cookie : response.getCookies()) {
            if ("remember-me".equals(cookie.getName()) && cookie.getMaxAge() == 0) {
                return true;
            }
        }
        return false;
    }

    /** Mirrors {@code AbstractRememberMeServices.encodeCookie} for test setup. */
    private String encodeCookieParts(String... tokens) {
        String joined = String.join(":", tokens);
        String encoded = Base64.getEncoder().encodeToString(joined.getBytes(StandardCharsets.UTF_8));
        StringBuilder withoutPadding = new StringBuilder(encoded);
        while (withoutPadding.charAt(withoutPadding.length() - 1) == '=') {
            withoutPadding.deleteCharAt(withoutPadding.length() - 1);
        }
        return withoutPadding.toString();
    }
}
