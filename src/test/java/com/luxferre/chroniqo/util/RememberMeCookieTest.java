package com.luxferre.chroniqo.util;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;

class RememberMeCookieTest {

    @Test
    void extractSeries_readsTheSeriesFromTheCookie() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie("remember-me", encode("mySeries=", "myToken")));

        assertThat(RememberMeCookie.extractSeries(request)).isEqualTo("mySeries=");
    }

    @Test
    void extractSeries_restoresPaddingForStrippedLengthsModuloThree() {
        // A 20-byte payload encodes to 28 base64 chars with one '=' pad; after
        // Spring strips the padding the length is 27 and must be restored with
        // exactly one '=' (not three).
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie("remember-me", encode("series-current", "token")));

        assertThat(RememberMeCookie.extractSeries(request)).isEqualTo("series-current");
    }

    @Test
    void extractSeries_withoutCookie_returnsNull() {
        assertThat(RememberMeCookie.extractSeries(new MockHttpServletRequest())).isNull();
    }

    @Test
    void extractSeries_withBlankCookieValue_returnsNull() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie("remember-me", " "));

        assertThat(RememberMeCookie.extractSeries(request)).isNull();
    }

    @Test
    void extractSeries_withNonBase64Value_returnsNull() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie("remember-me", "%%%not-base64%%%"));

        assertThat(RememberMeCookie.extractSeries(request)).isNull();
    }

    @Test
    void extractSeries_withoutSeparator_returnsNull() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie("remember-me", encode("onlyseries")));

        assertThat(RememberMeCookie.extractSeries(request)).isNull();
    }

    /** Mirrors the remember-me cookie format: Base64 of the URL-encoded "series:token". */
    private String encode(String... parts) {
        StringBuilder joined = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                joined.append(':');
            }
            joined.append(URLEncoder.encode(parts[i], StandardCharsets.UTF_8));
        }
        return Base64.getEncoder().withoutPadding()
                .encodeToString(joined.toString().getBytes(StandardCharsets.UTF_8));
    }
}
