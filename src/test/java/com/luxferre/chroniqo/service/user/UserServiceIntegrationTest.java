package com.luxferre.chroniqo.service.user;

import com.luxferre.chroniqo.model.Absence;
import com.luxferre.chroniqo.model.AbsenceType;
import com.luxferre.chroniqo.model.RememberMeToken;
import com.luxferre.chroniqo.model.TimeEntry;
import com.luxferre.chroniqo.model.TimeEntryStatus;
import com.luxferre.chroniqo.model.User;
import com.luxferre.chroniqo.repository.AbsenceRepository;
import com.luxferre.chroniqo.repository.RememberMeTokenRepository;
import com.luxferre.chroniqo.repository.TimeEntryRepository;
import com.luxferre.chroniqo.repository.UserRepository;
import com.luxferre.chroniqo.util.AuthTokens;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.AutoConfigureTestEntityManager;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
@AutoConfigureTestEntityManager
@WithMockUser("test@gmail.com")
class UserServiceIntegrationTest {

    private static final String TEST_USER_ID = "a0000000-0000-0000-0000-000000000001";

    @Autowired
    private UserService userService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private TimeEntryRepository timeEntryRepository;
    @Autowired
    private AbsenceRepository absenceRepository;
    @Autowired
    private RememberMeTokenRepository rememberMeTokenRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private EntityManager entityManager;

    private User testUser;

    @BeforeEach
    void setUp() {
        testUser = entityManager.find(User.class, TEST_USER_ID);
        testUser.setPasswordHash(passwordEncoder.encode("DeleteMe123!"));
        entityManager.flush();
    }

    @Test
    void deleteCurrentUserAccount_removesUserAndDependentRecords() {
        entityManager.persist(createTimeEntry(LocalDate.of(2026, 3, 3)));
        entityManager.persist(createAbsence(LocalDate.of(2026, 3, 4)));
        entityManager.flush();

        userService.deleteCurrentUserAccount("DeleteMe123!", null);
        entityManager.flush();
        entityManager.clear();

        assertThat(userRepository.findById(TEST_USER_ID)).isEmpty();
        assertThat(timeEntryRepository.count()).isZero();
        assertThat(absenceRepository.count()).isZero();
    }

    @Test
    void deleteCurrentUserAccount_wrongPassword_keepsUserAndDependentRecords() {
        entityManager.persist(createTimeEntry(LocalDate.of(2026, 3, 3)));
        entityManager.persist(createAbsence(LocalDate.of(2026, 3, 4)));
        entityManager.flush();

        assertThatThrownBy(() -> userService.deleteCurrentUserAccount("wrong-password", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("incorrect");

        entityManager.flush();
        entityManager.clear();

        assertThat(userRepository.findById(TEST_USER_ID)).isPresent();
        assertThat(timeEntryRepository.count()).isEqualTo(1);
        assertThat(absenceRepository.count()).isEqualTo(1);
    }

    // =========================================================================
    // Token flows (SEC-1: auth tokens are stored as SHA-256 hashes only)
    // =========================================================================

    @Test
    void verifyEmail_withHashedToken_enablesAccountAndClearsHash() {
        testUser.setEnabled(false);
        testUser.setVerificationTokenHash(AuthTokens.sha256Hex("secret-verification-token"));
        testUser.setVerificationTokenExpiryDate(LocalDateTime.now().plusHours(1));
        entityManager.flush();

        EmailVerificationResult result = userService.verifyEmail("secret-verification-token");

        // Session establishment depends on the test environment; either verified
        // outcome proves the hashed token was accepted.
        assertThat(result).isIn(EmailVerificationResult.VERIFIED_LOGGED_IN,
                EmailVerificationResult.VERIFIED_LOGIN_REQUIRED);
        assertThat(testUser.isEnabled()).isTrue();
        assertThat(testUser.getVerificationTokenHash()).isNull();
        assertThat(testUser.getVerificationTokenExpiryDate()).isNull();
    }

    @Test
    void verifyEmail_withLegacyPlaintextToken_returnsInvalid() {
        // Migration V11 invalidated all pending tokens: a user whose token was
        // still valid before the upgrade has no hash stored, so the plaintext
        // token from an old email must no longer work.
        testUser.setEnabled(false);
        testUser.setVerificationTokenExpiryDate(LocalDateTime.now().plusHours(1));
        entityManager.flush();

        assertThat(userService.verifyEmail("legacy-plaintext-token"))
                .isEqualTo(EmailVerificationResult.INVALID);
        assertThat(testUser.isEnabled()).isFalse();
    }

    @Test
    void resetPassword_withHashedToken_updatesPasswordAndClearsHash() {
        testUser.setResetTokenHash(AuthTokens.sha256Hex("secret-reset-token"));
        testUser.setResetTokenExpiryDate(LocalDateTime.now().plusMinutes(30));
        entityManager.flush();

        assertThat(userService.resetPassword("secret-reset-token", "NewSecure123!")).isTrue();
        entityManager.flush();
        entityManager.clear();

        User reloaded = entityManager.find(User.class, TEST_USER_ID);
        assertThat(passwordEncoder.matches("NewSecure123!", reloaded.getPasswordHash())).isTrue();
        assertThat(reloaded.getResetTokenHash()).isNull();
        assertThat(reloaded.getResetTokenExpiryDate()).isNull();
    }

    @Test
    void resetPassword_withLegacyPlaintextToken_returnsFalse() {
        // Migration V11 invalidated all pending tokens: even a token that was
        // still valid before the upgrade must no longer work.
        testUser.setResetTokenExpiryDate(LocalDateTime.now().plusMinutes(30));
        entityManager.flush();

        assertThat(userService.resetPassword("legacy-plaintext-token", "NewSecure123!")).isFalse();
        assertThat(passwordEncoder.matches("DeleteMe123!", testUser.getPasswordHash())).isTrue();
    }

    // =========================================================================
    // Device revocation (SEC-3: remember-me tokens and sessions)
    // =========================================================================

    @Test
    void changePassword_deletesOtherDeviceTokensAndKeepsTheCurrentSeries() {
        rememberMeToken("series-current", "Chrome · Windows");
        rememberMeToken("series-other", "Firefox · Linux");
        entityManager.flush();

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie("remember-me", rememberMeCookie("series-current", "token")));
        userService.changePassword(testUser.getEmail(), "DeleteMe123!", "NewSecure123!", null, request);
        entityManager.flush();
        entityManager.clear();

        assertThat(rememberMeTokenRepository.findById("series-current")).isPresent();
        assertThat(rememberMeTokenRepository.findById("series-other")).isEmpty();
        assertThat(rememberMeTokenRepository.findByUsernameOrderByLastUsedDesc(testUser.getEmail()))
                .hasSize(1);
    }

    @Test
    void resetPassword_deletesAllRememberMeTokens() {
        rememberMeToken("series-current", null);
        rememberMeToken("series-other", null);
        testUser.setResetTokenHash(AuthTokens.sha256Hex("secret-reset-token"));
        testUser.setResetTokenExpiryDate(LocalDateTime.now().plusMinutes(30));
        entityManager.flush();

        assertThat(userService.resetPassword("secret-reset-token", "NewSecure123!")).isTrue();
        entityManager.flush();
        entityManager.clear();

        assertThat(rememberMeTokenRepository.findByUsernameOrderByLastUsedDesc(testUser.getEmail()))
                .isEmpty();
    }

    @Test
    void deleteCurrentUserAccount_removesAllRememberMeTokens() {
        rememberMeToken("series-current", null);
        rememberMeToken("series-other", null);
        entityManager.flush();

        userService.deleteCurrentUserAccount("DeleteMe123!", null);
        entityManager.flush();
        entityManager.clear();

        assertThat(rememberMeTokenRepository.findByUsernameOrderByLastUsedDesc(testUser.getEmail()))
                .isEmpty();
    }

    private RememberMeToken rememberMeToken(String series, String label) {
        RememberMeToken token = new RememberMeToken();
        token.setSeries(series);
        token.setUser(testUser);
        token.setUsername(testUser.getEmail());
        token.setTokenHash(AuthTokens.sha256Hex("token-" + series));
        token.setDeviceLabel(label);
        token.setLastUsed(LocalDateTime.now());
        entityManager.persist(token);
        return token;
    }

    /** Mirrors the remember-me cookie format: Base64 of "series:token". */
    private String rememberMeCookie(String series, String token) {
        return Base64.getEncoder().withoutPadding()
                .encodeToString((series + ":" + token).getBytes());
    }

    private TimeEntry createTimeEntry(LocalDate date) {
        TimeEntry timeEntry = new TimeEntry();
        timeEntry.setUser(testUser);
        timeEntry.setDate(date);
        timeEntry.setStartTime(LocalTime.of(8, 0));
        timeEntry.setEndTime(LocalTime.of(16, 30));
        timeEntry.setBreakMinutes(30);
        timeEntry.setStatus(TimeEntryStatus.COMPLETED);
        return timeEntry;
    }

    private Absence createAbsence(LocalDate date) {
        Absence absence = new Absence();
        absence.setUser(testUser);
        absence.setDate(date);
        absence.setType(AbsenceType.VACATION);
        return absence;
    }
}
