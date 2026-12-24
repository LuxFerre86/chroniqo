package com.luxferre.chroniqo.service.security;

import com.luxferre.chroniqo.api.dto.TotpSetupResponse;
import com.luxferre.chroniqo.config.AppProperties;
import com.luxferre.chroniqo.model.RecoveryCode;
import com.luxferre.chroniqo.model.User;
import com.luxferre.chroniqo.repository.RecoveryCodeRepository;
import com.luxferre.chroniqo.repository.UserRepository;
import com.eatthepath.otp.TimeBasedOneTimePasswordGenerator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import javax.crypto.spec.SecretKeySpec;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for the TOTP service: secret setup, activation, verification
 * with clock drift and replay protection, and recovery codes. A fixed clock
 * keeps the time-based assertions deterministic.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("TotpService")
class TotpServiceTest {

    private static final String ENCRYPTION_KEY =
            "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";

    /** Fixed reference instant; all TOTP codes are computed against it. */
    private static final Instant NOW = Instant.parse("2026-12-24T10:15:00Z");

    @Mock
    private UserRepository userRepository;
    @Mock
    private RecoveryCodeRepository recoveryCodeRepository;
    @Mock
    private AppProperties appProperties;

    private TotpService totpService;
    private User user;
    private final TimeBasedOneTimePasswordGenerator totp = new TimeBasedOneTimePasswordGenerator();

    /** Minimal fake persistence: hash → entity, mirroring the repository behaviour. */
    private final Map<String, RecoveryCode> recoveryCodeStore = new HashMap<>();

    @BeforeEach
    void setUp() {
        AppProperties.TotpProperties totpProperties = new AppProperties.TotpProperties();
        totpProperties.setEncryptionKey(ENCRYPTION_KEY);
        lenient().when(appProperties.getTotp()).thenReturn(totpProperties);

        totpService = new TotpService(userRepository, recoveryCodeRepository, appProperties,
                Clock.fixed(NOW, ZoneOffset.UTC));
        user = new User();
        user.setId("user-1");
        user.setEmail("totp@example.com");
        user.setEnabled(true);
        lenient().when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(recoveryCodeRepository.saveAll(any())).thenAnswer(inv -> {
            List<RecoveryCode> codes = inv.getArgument(0);
            codes.forEach(code -> recoveryCodeStore.put(code.getCodeHash(), code));
            return codes;
        });
        lenient().when(recoveryCodeRepository.save(any(RecoveryCode.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        lenient().when(recoveryCodeRepository.findByUserAndCodeHashAndUsedAtIsNull(any(), any()))
                .thenAnswer(inv -> Optional.ofNullable(recoveryCodeStore.get(inv.getArgument(1)))
                        .filter(code -> !code.isUsed()));
        lenient().when(recoveryCodeRepository.deleteByUser(any(User.class))).thenAnswer(inv -> {
            recoveryCodeStore.clear();
            return 0L;
        });
    }

    private String totpCode(String base32Secret, Instant at) throws Exception {
        SecretKeySpec key = new SecretKeySpec(com.luxferre.chroniqo.util.Base32.decode(base32Secret), "RAW");
        return totp.generateOneTimePasswordString(key, at, Locale.ROOT);
    }

    // =========================================================================
    // availability
    // =========================================================================

    @Nested
    class Availability {

        @Test
        void isAvailable_reflectsConfiguration() {
            assertThat(totpService.isAvailable()).isTrue();

            totpProperties().setEncryptionKey("");
            assertThat(totpService.isAvailable()).isFalse();
        }

        @Test
        void beginSetup_withoutConfiguration_throwsUnavailable() {
            totpProperties().setEncryptionKey("");

            assertThatThrownBy(() -> totpService.beginSetup(user))
                    .isInstanceOf(TotpUnavailableException.class);
        }

        private AppProperties.TotpProperties totpProperties() {
            return appProperties.getTotp();
        }
    }

    // =========================================================================
    // setup and activation
    // =========================================================================

    @Nested
    class SetupAndEnable {

        @Test
        void beginSetup_storesEncryptedSecretAndReturnsEnrolmentMaterial() {
            TotpSetupResponse response = totpService.beginSetup(user);

            assertThat(response.otpauthUri()).startsWith("otpauth://totp/chroniqo%3Atotp%40example.com");
            assertThat(response.otpauthUri()).contains("secret=" + response.secret());
            assertThat(response.qrSvg()).startsWith("<svg").endsWith("</svg>");
            assertThat(response.secret()).matches("[A-Z2-7]{32}");
            assertThat(user.getTotpSecretCipher()).isNotBlank();
            assertThat(user.isTotpEnabled()).isFalse();
        }

        @Test
        void beginSetup_whenAlreadyEnabled_throwsAlreadyEnabled() {
            user.setTotpEnabled(true);

            assertThatThrownBy(() -> totpService.beginSetup(user))
                    .isInstanceOf(TotpAlreadyEnabledException.class);
        }

        @Test
        void beginSetup_replacesPreviousSecretAndStaysInactive() {
            totpService.beginSetup(user);
            String firstCipher = user.getTotpSecretCipher();

            totpService.beginSetup(user);

            assertThat(user.getTotpSecretCipher()).isNotEqualTo(firstCipher);
            assertThat(user.isTotpEnabled()).isFalse();
        }

        @Test
        void confirmEnable_withCorrectCode_activatesAndReturnsRecoveryCodes() throws Exception {
            TotpSetupResponse setup = totpService.beginSetup(user);
            String code = totpCode(setup.secret(), NOW);

            List<String> recoveryCodes = totpService.confirmEnable(user, code);

            assertThat(user.isTotpEnabled()).isTrue();
            assertThat(user.getTotpLastUsedStep()).isNotNull();
            assertThat(recoveryCodes).hasSize(10);
            assertThat(recoveryCodes).allMatch(code1 -> code1.matches("[0-9A-HJ-KM-NP-TV-Z]{4}-[0-9A-HJ-KM-NP-TV-Z]{4}"));

            ArgumentCaptor<List<RecoveryCode>> captor = ArgumentCaptor.forClass(List.class);
            verify(recoveryCodeRepository).saveAll(captor.capture());
            assertThat(captor.getValue()).hasSize(10);
            // Only hashes are stored (SEC-1), never the plaintexts.
            assertThat(captor.getValue())
                    .extracting(RecoveryCode::getCodeHash)
                    .hasSize(10)
                    .doesNotContainAnyElementsOf(recoveryCodes)
                    .allSatisfy(hash -> assertThat((String) hash).hasSize(64));
        }

        @Test
        void confirmEnable_withWrongCode_throwsAndStaysInactive() {
            totpService.beginSetup(user);

            assertThatThrownBy(() -> totpService.confirmEnable(user, "000000"))
                    .isInstanceOf(TotpCodeInvalidException.class);
            assertThat(user.isTotpEnabled()).isFalse();
        }

        @Test
        void confirmEnable_consumesCodeSoItCannotBeReusedForVerification() throws Exception {
            TotpSetupResponse setup = totpService.beginSetup(user);
            String code = totpCode(setup.secret(), NOW);

            totpService.confirmEnable(user, code);

            assertThat(totpService.verifyCode(user, code)).isFalse();
        }

        @Test
        void confirmEnable_replacesExistingRecoveryCodes() throws Exception {
            TotpSetupResponse setup = totpService.beginSetup(user);
            totpService.confirmEnable(user, totpCode(setup.secret(), NOW));

            user.setTotpEnabled(false);
            TotpSetupResponse secondSetup = totpService.beginSetup(user);
            totpService.confirmEnable(user, totpCode(secondSetup.secret(), NOW));

            // Once per activation: the previous code set is replaced.
            verify(recoveryCodeRepository, org.mockito.Mockito.times(2)).deleteByUser(user);
        }
    }

    // =========================================================================
    // verification (TOTP and recovery codes)
    // =========================================================================

    @Nested
    class Verification {

        private String secret;

        @BeforeEach
        void enable() throws Exception {
            TotpSetupResponse setup = totpService.beginSetup(user);
            secret = setup.secret();
            totpService.confirmEnable(user, totpCode(secret, NOW));
        }

        @Test
        void verifyCode_acceptsCodeFromTheNextStepThroughTheDriftWindow() throws Exception {
            // The activation consumed the current step; the next step's code
            // is still accepted through the ±1 drift window.
            String nextCode = totpCode(secret, NOW.plusSeconds(30));

            assertThat(totpService.verifyCode(user, nextCode)).isTrue();
        }

        @Test
        void verifyCode_acceptsFormattingVariants() throws Exception {
            String nextCode = totpCode(secret, NOW.plusSeconds(30));

            assertThat(totpService.verifyCode(user, " " + nextCode + " ")).isTrue();
        }

        @Test
        void verifyCode_rejectsReplayOfTheUsedStep() throws Exception {
            String nextCode = totpCode(secret, NOW.plusSeconds(30));
            assertThat(totpService.verifyCode(user, nextCode)).isTrue();

            // Same code again (or an older one): rejected because its step was consumed.
            assertThat(totpService.verifyCode(user, nextCode)).isFalse();
        }

        @Test
        void verifyCode_rejectsThePreviousStepAfterActivation() throws Exception {
            String previousCode = totpCode(secret, NOW.minusSeconds(30));

            assertThat(totpService.verifyCode(user, previousCode)).isFalse();
        }

        @Test
        void verifyCode_rejectsWrongDigits() {
            assertThat(totpService.verifyCode(user, "000000")).isFalse();
            assertThat(totpService.verifyCode(user, "")).isFalse();
            assertThat(totpService.verifyCode(user, null)).isFalse();
        }

        @Test
        void verifyCode_disabledUser_returnsFalseWithoutTouchingSecrets() {
            user.setTotpEnabled(false);

            assertThat(totpService.verifyCode(user, "123456")).isFalse();
            verify(recoveryCodeRepository, never()).findByUserAndCodeHashAndUsedAtIsNull(any(), any());
        }

        @Test
        void verifyCode_consumesRecoveryCodeExactlyOnce() {
            List<String> codes = recoveryCodesFromEnable();
            String first = codes.get(0);

            assertThat(totpService.verifyCode(user, first)).isTrue();
            assertThat(totpService.verifyCode(user, first)).isFalse();
        }

        @Test
        void verifyCode_acceptsRecoveryCodeWithSpacesInsteadOfDash() {
            List<String> codes = recoveryCodesFromEnable();

            assertThat(totpService.verifyCode(user, codes.get(1).replace("-", " ").toLowerCase())).isTrue();
        }

        @Test
        void verifyCode_unknownRecoveryCode_returnsFalse() {
            assertThat(totpService.verifyCode(user, "ABCD-EFGH")).isFalse();
        }

        @Test
        void verifyCode_withUnrecoverableSecret_treatedAsWrongCode() {
            user.setTotpSecretCipher("garbage-not-base64!");

            assertThat(totpService.verifyCode(user, "123456")).isFalse();
        }

        private List<String> recoveryCodesFromEnable() {
            // Re-run the activation to get a fresh set of plaintext recovery codes.
            user.setTotpEnabled(false);
            TotpSetupResponse setup = totpService.beginSetup(user);
            try {
                return totpService.confirmEnable(user, totpCode(setup.secret(), NOW));
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }
    }

    // =========================================================================
    // disable
    // =========================================================================

    @Nested
    class Disable {

        @Test
        void disable_clearsSecretAndRecoveryCodes() throws Exception {
            TotpSetupResponse setup = totpService.beginSetup(user);
            totpService.confirmEnable(user, totpCode(setup.secret(), NOW));

            totpService.disable(user);

            assertThat(user.isTotpEnabled()).isFalse();
            assertThat(user.getTotpSecretCipher()).isNull();
            assertThat(user.getTotpLastUsedStep()).isNull();
            // Once during activation, once during the disable.
            verify(recoveryCodeRepository, org.mockito.Mockito.times(2)).deleteByUser(user);
            verify(userRepository, org.mockito.Mockito.atLeastOnce()).save(user);
        }
    }

    // =========================================================================
    // startup configuration check
    // =========================================================================

    @Nested
    class StartupCheck {

        @Test
        void checkConfiguration_withUsersDependingOnTotp_requiresEncryptionKey() {
            totpProperties().setEncryptionKey("");
            when(userRepository.existsByTotpEnabledTrue()).thenReturn(true);
            TotpService service = new TotpService(userRepository, recoveryCodeRepository, appProperties,
                    Clock.fixed(NOW, ZoneOffset.UTC));

            assertThatThrownBy(service::checkConfiguration)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("TOTP_ENCRYPTION_KEY");
        }

        @Test
        void checkConfiguration_withoutUsers_isLenientAboutMissingKey() {
            totpProperties().setEncryptionKey("");
            when(userRepository.existsByTotpEnabledTrue()).thenReturn(false);
            TotpService service = new TotpService(userRepository, recoveryCodeRepository, appProperties,
                    Clock.fixed(NOW, ZoneOffset.UTC));

            service.checkConfiguration();
        }

        private AppProperties.TotpProperties totpProperties() {
            return appProperties.getTotp();
        }
    }
}
