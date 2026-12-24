package com.luxferre.chroniqo.api;

import com.eatthepath.otp.TimeBasedOneTimePasswordGenerator;
import com.luxferre.chroniqo.model.User;
import com.luxferre.chroniqo.repository.RecoveryCodeRepository;
import com.luxferre.chroniqo.repository.RememberMeTokenRepository;
import com.luxferre.chroniqo.repository.UserRepository;
import com.luxferre.chroniqo.util.AuthTokens;
import com.luxferre.chroniqo.util.Base32;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import javax.crypto.spec.SecretKeySpec;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end tests of the two-factor login flow (AUTH-2) against the real
 * security filter chain and the H2 test database: the password step, the
 * pending state, TOTP and recovery-code verification, brute-force lockout and
 * the settings setup/disable flows.
 */
@SpringBootTest
@DisplayName("Two-factor authentication")
class TwoFactorAuthenticationTest {

    private static final String PASSWORD = "Secur3P@ssword";
    private static final AtomicInteger EMAIL_SEQUENCE = new AtomicInteger();
    private static final Pattern STRING_FIELD = Pattern.compile("\"(\\w+)\"\\s*:\\s*\"([^\"]*)\"");
    private static final Pattern ARRAY_FIELD = Pattern.compile("\"(\\w+)\"\\s*:\\s*\\[([^]]*)\\]");
    private static final Pattern STRING_ITEM = Pattern.compile("\"([^\"]*)\"");

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private RecoveryCodeRepository recoveryCodeRepository;
    @Autowired
    private RememberMeTokenRepository rememberMeTokenRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private final TimeBasedOneTimePasswordGenerator totp = new TimeBasedOneTimePasswordGenerator();

    private MockMvc mockMvc;
    private String email;
    /** Base32 secret from the most recent setup response, like the authenticator app has it. */
    private String currentSecret;

    @BeforeEach
    void createUser() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        email = "2fa-" + EMAIL_SEQUENCE.incrementAndGet() + "@example.com";
        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(PASSWORD));
        user.setFirstName("Two");
        user.setLastName("Factor");
        user.setWeeklyTargetHours(java.math.BigDecimal.valueOf(40));
        user.setEnabled(true);
        userRepository.save(user);
    }

    @AfterEach
    void deleteUser() {
        userRepository.findByEmail(email).ifPresent(user -> {
            // CRUD-style deletes run in their own transaction; derived delete
            // queries would need one. H2 create-drop has no ON DELETE CASCADE,
            // so the children go first.
            recoveryCodeRepository.deleteAll(recoveryCodeRepository.findByUserOrderByCreatedAtAsc(user));
            rememberMeTokenRepository.findByUsernameOrderByLastUsedDesc(email)
                    .forEach(rememberMeTokenRepository::delete);
            userRepository.delete(user);
        });
    }

    /**
     * Sends a matching {@code XSRF-TOKEN} cookie and {@code X-XSRF-TOKEN}
     * header like the SPA does. Unlike {@link ApiSecurityTest#csrf()} this
     * variant keeps cookies that were already added to the request (the
     * pending two-factor cookie must survive).
     */
    private static RequestPostProcessor csrf() {
        String token = UUID.randomUUID().toString();
        return request -> {
            Cookie[] existing = request.getCookies();
            Cookie[] all = new Cookie[(existing == null ? 0 : existing.length) + 1];
            if (existing != null) {
                System.arraycopy(existing, 0, all, 0, existing.length);
            }
            all[all.length - 1] = new Cookie("XSRF-TOKEN", token);
            request.setCookies(all);
            request.addHeader("X-XSRF-TOKEN", token);
            return request;
        };
    }

    /**
     * Performs the settings setup flow (login → setup → enable) and returns
     * the plaintext recovery codes; the secret is kept in {@link #currentSecret}.
     *
     * <p>Activation consumes the current TOTP step, so any later verification
     * in the same test must use the code of the next step ({@code now + 30 s})
     * or a recovery code.
     */
    private List<String> enableTwoFactor() throws Exception {
        MockHttpSession session = loginWithoutTwoFactor();
        MvcResult setup = mockMvc.perform(post("/api/me/totp/setup").with(csrf()).session(session))
                .andExpect(status().isOk())
                .andReturn();
        currentSecret = stringField(setup, "secret");

        String code = totpCode(currentSecret, Instant.now());
        MvcResult enable = mockMvc.perform(post("/api/me/totp/enable").with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return stringArray(enable, "recoveryCodes");
    }

    /** Logs in with the password only (works because 2FA is not yet enabled). */
    private MockHttpSession loginWithoutTwoFactor() throws Exception {
        MvcResult login = mockMvc.perform(post("/api/auth/login").with(csrf())
                        .param("username", email).param("password", PASSWORD))
                .andExpect(status().isNoContent())
                .andReturn();
        return (MockHttpSession) login.getRequest().getSession(false);
    }

    /**
     * Full login (password step + second factor) for a user whose 2FA was
     * enabled by {@link #enableTwoFactor()}.
     */
    private MockHttpSession fullLogin() throws Exception {
        MvcResult login = startTwoFactorLogin(false);
        MvcResult verify = verifyTwoFactor(login, totpCode(currentSecret, Instant.now().plusSeconds(30)));
        assertThat(verify.getResponse().getStatus()).as("2FA verify").isEqualTo(204);
        return (MockHttpSession) verify.getRequest().getSession(false);
    }

    /** Performs the password step for a 2FA user and returns the 202 result. */
    private MvcResult startTwoFactorLogin(boolean rememberMe) throws Exception {
        return mockMvc.perform(post("/api/auth/login").with(csrf())
                        .param("username", email).param("password", PASSWORD)
                        .param("remember-me", Boolean.toString(rememberMe)))
                .andExpect(status().isAccepted())
                .andExpect(content().string(containsString("TOTP_REQUIRED")))
                .andReturn();
    }

    /** Performs the second factor for the pending login of {@code login}. */
    private MvcResult verifyTwoFactor(MvcResult login, String code) throws Exception {
        return mockMvc.perform(post("/api/auth/2fa/verify").with(csrf())
                        .cookie(new Cookie("TOTP_PENDING", pendingCookie(login)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\"}"))
                .andReturn();
    }

    private String pendingCookie(MvcResult result) {
        return result.getResponse().getHeaders(HttpHeaders.SET_COOKIE).stream()
                .filter(c -> c.startsWith("TOTP_PENDING="))
                .map(c -> c.substring("TOTP_PENDING=".length(), c.indexOf(';')))
                .findFirst().orElseThrow();
    }

    private String totpCode(String base32Secret, Instant at) throws Exception {
        SecretKeySpec key = new SecretKeySpec(Base32.decode(base32Secret), "RAW");
        return totp.generateOneTimePasswordString(key, at, Locale.ROOT);
    }

    private static String stringField(MvcResult result, String field) throws java.io.UnsupportedEncodingException {
        String body = result.getResponse().getContentAsString();
        Matcher matcher = STRING_FIELD.matcher(body);
        while (matcher.find()) {
            if (matcher.group(1).equals(field)) {
                return matcher.group(2);
            }
        }
        throw new AssertionError("Field " + field + " not found in " + body);
    }

    private static List<String> stringArray(MvcResult result, String field) throws java.io.UnsupportedEncodingException {
        String body = result.getResponse().getContentAsString();
        Matcher matcher = ARRAY_FIELD.matcher(body);
        while (matcher.find()) {
            if (matcher.group(1).equals(field)) {
                List<String> values = new ArrayList<>();
                Matcher item = STRING_ITEM.matcher(matcher.group(2));
                while (item.find()) {
                    values.add(item.group(1));
                }
                return values;
            }
        }
        throw new AssertionError("Array field " + field + " not found in " + body);
    }

    // ---- login flow ----------------------------------------------------------

    @Test
    void login_withTwoFactor_returns202WithPendingCookieAndNoSession() throws Exception {
        enableTwoFactor();

        MvcResult login = startTwoFactorLogin(false);

        assertThat(pendingCookie(login)).isNotBlank();

        // Even the session id the login issued must not grant access: the
        // authenticated context was dropped again for the second factor.
        String jsessionId = login.getResponse().getCookie("JSESSIONID") == null
                ? null
                : login.getResponse().getCookie("JSESSIONID").getValue();
        if (jsessionId != null) {
            mockMvc.perform(get("/api/me").cookie(new Cookie("JSESSIONID", jsessionId)))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(get("/api/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void login_withTwoFactor_defersRememberMeCookie() throws Exception {
        enableTwoFactor();

        MvcResult login = startTwoFactorLogin(true);

        assertThat(login.getResponse().getHeaders(HttpHeaders.SET_COOKIE))
                .noneMatch(c -> c.startsWith("remember-me="));
        assertThat(pendingCookie(login)).isNotBlank();
    }

    @Test
    void verify_withCorrectCode_establishesSession() throws Exception {
        enableTwoFactor();
        MvcResult login = startTwoFactorLogin(false);

        // The activation consumed the current step; the next step's code passes
        // through the ±1 drift window.
        MvcResult verify = verifyTwoFactor(login, totpCode(currentSecret, Instant.now().plusSeconds(30)));

        assertThat(verify.getResponse().getStatus()).isEqualTo(204);
        MockHttpSession session = (MockHttpSession) verify.getRequest().getSession(false);
        assertThat(session).isNotNull();
        mockMvc.perform(get("/api/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.twoFactorEnabled").value(true));
        assertThat(userRepository.findByEmail(email).orElseThrow().getLastLoginAt()).isNotNull();
    }

    @Test
    void verify_withWrongCode_returns401WithStableCode() throws Exception {
        enableTwoFactor();
        MvcResult login = startTwoFactorLogin(false);

        verifyTwoFactor(login, "000000");

        mockMvc.perform(post("/api/auth/2fa/verify").with(csrf())
                        .cookie(new Cookie("TOTP_PENDING", pendingCookie(login)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"000000\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOTP_INVALID"));
    }

    @Test
    void verify_withoutPendingCookie_returnsPendingExpired() throws Exception {
        mockMvc.perform(post("/api/auth/2fa/verify").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"123456\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOTP_PENDING_EXPIRED"));
    }

    @Test
    void verify_fiveWrongCodes_dropPendingAndLockTheAccount() throws Exception {
        enableTwoFactor();
        MvcResult login = startTwoFactorLogin(false);
        Cookie pending = new Cookie("TOTP_PENDING", pendingCookie(login));

        for (int attempt = 1; attempt <= 4; attempt++) {
            mockMvc.perform(post("/api/auth/2fa/verify").with(csrf()).cookie(pending)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"code\":\"000000\"}"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("TOTP_INVALID"));
        }
        mockMvc.perform(post("/api/auth/2fa/verify").with(csrf()).cookie(pending)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"000000\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOTP_PENDING_EXPIRED"));

        // The account is locked exactly like after five wrong passwords.
        mockMvc.perform(post("/api/auth/login").with(csrf())
                        .param("username", email).param("password", PASSWORD))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("LOGIN_FAILED"));
    }

    @Test
    void verify_afterTotpReplay_isRejected() throws Exception {
        enableTwoFactor();
        // Next step's code (the current one was consumed by the activation).
        String code = totpCode(currentSecret, Instant.now().plusSeconds(30));

        MvcResult first = startTwoFactorLogin(false);
        assertThat(verifyTwoFactor(first, code).getResponse().getStatus()).isEqualTo(204);

        MvcResult second = startTwoFactorLogin(false);
        verifyTwoFactor(second, code);

        mockMvc.perform(post("/api/auth/2fa/verify").with(csrf())
                        .cookie(new Cookie("TOTP_PENDING", pendingCookie(second)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOTP_INVALID"));
    }

    @Test
    void verify_withRecoveryCode_logsInOnce() throws Exception {
        List<String> recoveryCodes = enableTwoFactor();
        assertThat(recoveryCodes).hasSize(10);

        MvcResult login = startTwoFactorLogin(false);
        assertThat(verifyTwoFactor(login, recoveryCodes.get(0)).getResponse().getStatus())
                .isEqualTo(204);

        // The recovery code is single-use: the second login must use another one.
        MvcResult second = startTwoFactorLogin(false);
        verifyTwoFactor(second, recoveryCodes.get(0));

        mockMvc.perform(post("/api/auth/2fa/verify").with(csrf())
                        .cookie(new Cookie("TOTP_PENDING", pendingCookie(second)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + recoveryCodes.get(0) + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOTP_INVALID"));
    }

    @Test
    void verify_withRememberMe_issuesRememberMeCookieAfterSecondFactor() throws Exception {
        enableTwoFactor();

        MvcResult login = startTwoFactorLogin(true);
        assertThat(login.getResponse().getHeaders(HttpHeaders.SET_COOKIE))
                .noneMatch(c -> c.startsWith("remember-me="));

        MvcResult verify = mockMvc.perform(post("/api/auth/2fa/verify").with(csrf())
                        .cookie(new Cookie("TOTP_PENDING", pendingCookie(login)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + totpCode(currentSecret, Instant.now().plusSeconds(30)) + "\"}"))
                .andExpect(status().isNoContent())
                .andExpect(cookie().exists("remember-me"))
                .andReturn();

        // The remembered device can come back without the second factor.
        Cookie rememberMe = verify.getResponse().getCookie("remember-me");
        mockMvc.perform(get("/api/me").cookie(rememberMe))
                .andExpect(status().isOk());
    }

    // ---- settings flow -------------------------------------------------------

    @Test
    void setup_returnsQrSvgOtpauthUriAndSecret() throws Exception {
        MockHttpSession session = loginWithoutTwoFactor();

        mockMvc.perform(post("/api/me/totp/setup").with(csrf()).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.otpauthUri").value(containsString("otpauth://totp/")))
                .andExpect(jsonPath("$.otpauthUri").value(containsString("issuer=chroniqo")))
                .andExpect(jsonPath("$.secret").isNotEmpty())
                .andExpect(jsonPath("$.qrSvg").value(containsString("<svg")));

        assertThat(userRepository.findByEmail(email).orElseThrow().getTotpSecretCipher()).isNotBlank();
        assertThat(userRepository.findByEmail(email).orElseThrow().isTotpEnabled()).isFalse();
    }

    @Test
    void setup_whenAlreadyEnabled_returns409() throws Exception {
        enableTwoFactor();
        MockHttpSession session = fullLogin();

        mockMvc.perform(post("/api/me/totp/setup").with(csrf()).session(session))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TOTP_ALREADY_ENABLED"));
    }

    @Test
    void enable_withWrongCode_returns400AndKeepsTwoFactorInactive() throws Exception {
        MockHttpSession session = loginWithoutTwoFactor();
        mockMvc.perform(post("/api/me/totp/setup").with(csrf()).session(session))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/me/totp/enable").with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"000000\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TOTP_INVALID"));

        assertThat(userRepository.findByEmail(email).orElseThrow().isTotpEnabled()).isFalse();
    }

    @Test
    void enable_returnsRecoveryCodesOnceAndStoresHashesOnly() throws Exception {
        List<String> recoveryCodes = enableTwoFactor();

        assertThat(recoveryCodes).hasSize(10);
        assertThat(recoveryCodeRepository.findByUserOrderByCreatedAtAsc(
                        userRepository.findByEmail(email).orElseThrow()))
                .hasSize(10)
                .allSatisfy(code -> {
                    assertThat(code.getCodeHash()).hasSize(64);
                    assertThat(recoveryCodes).doesNotContain(code.getCodeHash());
                });
    }

    @Test
    void disable_withWrongPassword_returns400AndKeepsTwoFactorActive() throws Exception {
        enableTwoFactor();
        MockHttpSession session = fullLogin();

        mockMvc.perform(post("/api/me/totp/disable").with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"wrong\",\"code\":\"123456\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));

        assertThat(userRepository.findByEmail(email).orElseThrow().isTotpEnabled()).isTrue();
    }

    @Test
    void disable_withPasswordAndCode_deactivatesAndClearsRecoveryCodes() throws Exception {
        List<String> recoveryCodes = enableTwoFactor();
        MockHttpSession session = fullLogin();

        mockMvc.perform(post("/api/me/totp/disable").with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"" + PASSWORD + "\",\"code\":\"" + recoveryCodes.get(0) + "\"}"))
                .andExpect(status().isNoContent());

        User user = userRepository.findByEmail(email).orElseThrow();
        assertThat(user.isTotpEnabled()).isFalse();
        assertThat(user.getTotpSecretCipher()).isNull();
        assertThat(recoveryCodeRepository.findByUserOrderByCreatedAtAsc(user)).isEmpty();
    }

    // ---- critical actions ----------------------------------------------------

    @Test
    void changePassword_withTwoFactor_requiresCode() throws Exception {
        enableTwoFactor();
        MockHttpSession session = fullLogin();

        mockMvc.perform(put("/api/me/password").with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + PASSWORD
                                + "\",\"newPassword\":\"NewSecur3P@ssword\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TOTP_CODE_REQUIRED"));
    }

    @Test
    void changePassword_withTwoFactor_acceptsRecoveryCodeAsFallback() throws Exception {
        List<String> recoveryCodes = enableTwoFactor();
        MockHttpSession session = fullLogin();

        mockMvc.perform(put("/api/me/password").with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + PASSWORD
                                + "\",\"newPassword\":\"NewSecur3P@ssword\",\"totpCode\":\""
                                + recoveryCodes.get(0) + "\"}"))
                .andExpect(status().isNoContent());
    }

    @Test
    void changePassword_withoutTwoFactor_stillWorksWithoutCode() throws Exception {
        MockHttpSession session = loginWithoutTwoFactor();

        mockMvc.perform(put("/api/me/password").with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + PASSWORD
                                + "\",\"newPassword\":\"NewSecur3P@ssword\"}"))
                .andExpect(status().isNoContent());
    }

    @Test
    void deleteAccount_withTwoFactor_requiresCode() throws Exception {
        List<String> recoveryCodes = enableTwoFactor();
        MockHttpSession session = fullLogin();

        mockMvc.perform(delete("/api/me").with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TOTP_CODE_REQUIRED"));
        assertThat(userRepository.findByEmail(email)).isPresent();

        // The recovery code works as fallback for the deletion as well.
        mockMvc.perform(delete("/api/me").with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"" + PASSWORD
                                + "\",\"totpCode\":\"" + recoveryCodes.get(1) + "\"}"))
                .andExpect(status().isNoContent());
        assertThat(userRepository.findByEmail(email)).isEmpty();
    }

    // ---- password reset interplay -------------------------------------------

    @Test
    void passwordReset_keepsTwoFactorEnabled() throws Exception {
        enableTwoFactor();

        mockMvc.perform(post("/api/auth/password-reset/request").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\"}"))
                .andExpect(status().isAccepted());

        // The plaintext reset token only exists in the (unreachable in tests)
        // email; plant the hash directly, exactly the way the service does.
        String newToken = "test-reset-token";
        User user = userRepository.findByEmail(email).orElseThrow();
        user.setResetTokenHash(AuthTokens.sha256Hex(newToken));
        user.setResetTokenExpiryDate(LocalDateTime.now().plusMinutes(30));
        userRepository.save(user);

        mockMvc.perform(post("/api/auth/password-reset/confirm").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + newToken + "\",\"newPassword\":\"BrandNew3P@ssword\"}"))
                .andExpect(status().isNoContent());

        assertThat(userRepository.findByEmail(email).orElseThrow().isTotpEnabled()).isTrue();

        mockMvc.perform(post("/api/auth/login").with(csrf())
                        .param("username", email).param("password", "BrandNew3P@ssword"))
                .andExpect(status().isAccepted())
                .andExpect(content().string(containsString("TOTP_REQUIRED")));
    }

    @Test
    void config_exposesTwoFactorAvailability() throws Exception {
        mockMvc.perform(get("/api/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.twoFactorAvailable").value(true));
    }
}
