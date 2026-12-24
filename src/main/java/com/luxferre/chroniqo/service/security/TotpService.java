package com.luxferre.chroniqo.service.security;

import com.eatthepath.otp.TimeBasedOneTimePasswordGenerator;
import com.luxferre.chroniqo.api.dto.TotpSetupResponse;
import com.luxferre.chroniqo.config.AppProperties;
import com.luxferre.chroniqo.i18n.Messages;
import com.luxferre.chroniqo.model.RecoveryCode;
import com.luxferre.chroniqo.model.User;
import com.luxferre.chroniqo.repository.RecoveryCodeRepository;
import com.luxferre.chroniqo.repository.UserRepository;
import com.luxferre.chroniqo.util.AuthTokens;
import com.luxferre.chroniqo.util.Base32;
import com.luxferre.chroniqo.util.SecretCipher;
import io.nayuki.qrcodegen.QrCode;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Two-factor authentication with time-based one-time passwords (AUTH-2).
 *
 * <p>Secrets are generated server-side (20 bytes of entropy, RFC 4648 Base32
 * for the {@code otpauth://} URI), encrypted with AES-256-GCM
 * ({@link SecretCipher}) and stored on the user. A generated secret becomes
 * active only after the user confirmed a code from it
 * ({@link #confirmEnable}). Verification accepts codes from the previous,
 * current and next 30-second step to compensate for clock drift, and a
 * successfully used step is recorded so the same code cannot be replayed.
 *
 * <p>Recovery codes are the fallback factor: ten single-use codes, stored
 * exclusively as SHA-256 hashes (SEC-1 standard) and shown to the user exactly
 * once. They can be used everywhere a TOTP code is expected.
 *
 * <p>The feature is available only when the encryption key is configured;
 * without it the app runs normally, the UI hides 2FA and direct API calls are
 * rejected with {@link TotpUnavailableException}.
 *
 * @author Luxferre86
 * @since 23.12.2026
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class TotpService {

    /** Entropy of the generated secrets in bytes (160 bits, RFC 6238 recommendation). */
    static final int SECRET_LENGTH_BYTES = 20;

    /** Number of recovery codes generated on activation. */
    static final int RECOVERY_CODE_COUNT = 10;

    /** Length of a recovery code in characters (displayed as {@code XXXX-XXXX}). */
    static final int RECOVERY_CODE_LENGTH = 8;

    /**
     * Alphabet for recovery codes: digits and letters without the ambiguous
     * pairs I/1, L/1, O/0, U/V.
     */
    static final String RECOVERY_CODE_ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";

    private static final String ISSUER = "chroniqo";
    private static final int TOTP_DIGITS = 6;
    private static final Duration TOTP_PERIOD = Duration.ofSeconds(30);
    /** Codes from one step before and after the current one are still accepted. */
    private static final int CLOCK_DRIFT_STEPS = 1;

    private final UserRepository userRepository;
    private final RecoveryCodeRepository recoveryCodeRepository;
    private final AppProperties appProperties;
    private final Clock clock;

    private final SecureRandom random = new SecureRandom();
    private final TimeBasedOneTimePasswordGenerator totp = createGenerator();
    private volatile SecretCipher cipher;

    /**
     * Creates the TOTP generator for the standard parameters of authenticator
     * apps: HMAC-SHA1, six digits, 30-second steps.
     *
     * @return the configured generator
     * @throws IllegalStateException if the JVM does not support HMAC-SHA1
     */
    private static TimeBasedOneTimePasswordGenerator createGenerator() {
        try {
            return new TimeBasedOneTimePasswordGenerator(TOTP_PERIOD, TOTP_DIGITS,
                    TimeBasedOneTimePasswordGenerator.TOTP_ALGORITHM_HMAC_SHA1);
        } catch (NoSuchAlgorithmException e) {
            // The Java specification requires every platform to support HMAC-SHA1.
            throw new IllegalStateException("HMAC-SHA1 algorithm not available", e);
        }
    }

    /**
     * Returns whether two-factor authentication is available on this instance.
     *
     * @return {@code true} when the encryption key is configured
     */
    public boolean isAvailable() {
        return appProperties.getTotp().isConfigured();
    }

    /**
     * Starts the setup for a user: generates a fresh secret, stores it
     * encrypted and returns everything needed to enrol an authenticator app.
     * The secret is not active yet; the user confirms it with
     * {@link #confirmEnable}. A repeated setup replaces the previous
     * unconfirmed secret.
     *
     * @param user the user setting up 2FA; must not have 2FA enabled
     * @return the {@code otpauth://} URI, the Base32 secret for manual entry
     *         and the QR code as SVG
     * @throws TotpUnavailableException when the server has no encryption key
     * @throws TotpAlreadyEnabledException when 2FA is already active
     */
    @Transactional
    public TotpSetupResponse beginSetup(User user) {
        requireAvailable();
        if (user.isTotpEnabled()) {
            throw new TotpAlreadyEnabledException(Messages.get("error.totp.alreadyEnabled"));
        }

        byte[] secret = new byte[SECRET_LENGTH_BYTES];
        random.nextBytes(secret);
        user.setTotpSecretCipher(cipher().encrypt(secret));
        user.setTotpEnabled(false);
        user.setTotpLastUsedStep(null);
        userRepository.save(user);

        String encodedSecret = Base32.encode(secret);
        String otpauthUri = buildOtpauthUri(user.getEmail(), encodedSecret);
        log.info("TOTP setup started for user {}", user.getId());
        return new TotpSetupResponse(otpauthUri, encodedSecret, toSvg(otpauthUri));
    }

    /**
     * Confirms a started setup with a code from the user's authenticator app
     * and activates the second factor. Ten recovery codes are generated; only
     * their SHA-256 hashes are stored, the plaintexts are returned exactly
     * once.
     *
     * @param user the user confirming the setup; must have an unconfirmed secret
     * @param code the current TOTP code
     * @return the plaintext recovery codes, shown once
     * @throws TotpAlreadyEnabledException when 2FA is already active or no
     *         setup is pending
     * @throws TotpCodeInvalidException if the code is wrong
     */
    @Transactional
    public List<String> confirmEnable(User user, String code) {
        requireAvailable();
        if (user.isTotpEnabled() || user.getTotpSecretCipher() == null) {
            throw new TotpAlreadyEnabledException(Messages.get("error.totp.alreadyEnabled"));
        }

        Long usedStep = verifyTotp(user, code);
        if (usedStep == null) {
            log.info("TOTP activation rejected for user {}: wrong code", user.getId());
            throw new TotpCodeInvalidException(Messages.get("error.totp.invalidCode"));
        }

        user.setTotpEnabled(true);
        user.setTotpLastUsedStep(usedStep);
        recoveryCodeRepository.deleteByUser(user);
        List<RecoveryCode> codes = new ArrayList<>(RECOVERY_CODE_COUNT);
        List<String> plaintexts = new ArrayList<>(RECOVERY_CODE_COUNT);
        for (int i = 0; i < RECOVERY_CODE_COUNT; i++) {
            String plaintext = generateRecoveryCode();
            plaintexts.add(plaintext);
            RecoveryCode recoveryCode = new RecoveryCode();
            recoveryCode.setUser(user);
            recoveryCode.setCodeHash(AuthTokens.sha256Hex(normalizeCode(plaintext)));
            codes.add(recoveryCode);
        }
        recoveryCodeRepository.saveAll(codes);
        userRepository.save(user);
        log.info("Two-factor authentication enabled for user {}", user.getId());
        return plaintexts;
    }

    /**
     * Verifies a second-factor code: a six-digit code is treated as TOTP, any
     * other input as a recovery code. A successfully used recovery code is
     * consumed immediately; a successfully used TOTP step is recorded so the
     * same code cannot be replayed within or after its window.
     *
     * @param user the user to verify; 2FA must be enabled
     * @param code the code as entered by the user
     * @return {@code true} if the code is valid
     */
    @Transactional
    public boolean verifyCode(User user, String code) {
        String normalized = normalizeCode(code);
        if (normalized.isEmpty() || !user.isTotpEnabled()) {
            return false;
        }
        if (normalized.chars().allMatch(ch -> ch >= '0' && ch <= '9') && normalized.length() == TOTP_DIGITS) {
            Long step = verifyTotp(user, normalized);
            if (step != null) {
                user.setTotpLastUsedStep(step);
                userRepository.save(user);
                return true;
            }
            return false;
        }
        return consumeRecoveryCode(user, normalized);
    }

    /**
     * Deactivates two-factor authentication and deletes the secret and all
     * recovery codes.
     *
     * @param user the user whose 2FA is removed
     */
    @Transactional
    public void disable(User user) {
        user.setTotpEnabled(false);
        user.setTotpSecretCipher(null);
        user.setTotpLastUsedStep(null);
        recoveryCodeRepository.deleteByUser(user);
        userRepository.save(user);
        log.info("Two-factor authentication disabled for user {}", user.getId());
    }

    /**
     * Fails fast on a misconfigured encryption key and on the inconsistent
     * state of an encryption-key removal while users still rely on 2FA —
     * those users could never log in again.
     *
     * @throws IllegalStateException when the configured key is invalid or a
     *         missing key would lock out existing two-factor users
     */
    @PostConstruct
    void checkConfiguration() {
        if (appProperties.getTotp().isConfigured()) {
            cipher();
            return;
        }
        if (userRepository.existsByTotpEnabledTrue()) {
            throw new IllegalStateException(
                    "Users with enabled two-factor authentication exist, but TOTP_ENCRYPTION_KEY "
                            + "is not configured. Restore the key or disable 2FA in the database, "
                            + "otherwise those users cannot log in.");
        }
    }

    /**
     * Verifies a TOTP code against the user's encrypted secret. Accepts codes
     * from up to {@value #CLOCK_DRIFT_STEPS} steps around the current one and
     * rejects steps that were used before (anti-replay).
     *
     * @param user the user with an encrypted secret on record
     * @param code the normalized code
     * @return the unix-time step of the accepted code, or {@code null} if no
     *         step matched
     */
    private Long verifyTotp(User user, String code) {
        if (user.getTotpSecretCipher() == null) {
            return null;
        }
        byte[] secret;
        try {
            secret = cipher().decrypt(user.getTotpSecretCipher());
        } catch (IllegalArgumentException e) {
            // Unrecoverable without the original key; treat like a wrong code.
            log.error("TOTP secret could not be decrypted for user {}", user.getId());
            return null;
        }
        SecretKeySpec key = new SecretKeySpec(secret, "RAW");
        long currentStep = Instant.now(clock).getEpochSecond() / TOTP_PERIOD.toSeconds();
        Long lastUsedStep = user.getTotpLastUsedStep();
        for (int offset = -CLOCK_DRIFT_STEPS; offset <= CLOCK_DRIFT_STEPS; offset++) {
            long step = currentStep + offset;
            if (lastUsedStep != null && step <= lastUsedStep) {
                continue;
            }
            String expected;
            try {
                expected = totp.generateOneTimePasswordString(key,
                        Instant.ofEpochSecond(step * TOTP_PERIOD.toSeconds()), Locale.ROOT);
            } catch (java.security.InvalidKeyException e) {
                // The decrypted secret is not usable as an HMAC key; treat like a wrong code.
                log.error("TOTP secret is not a valid HMAC key for user {}", user.getId());
                return null;
            }
            if (MessageDigestEquals.equalsConstantTime(expected, code)) {
                return step;
            }
        }
        return null;
    }

    /**
     * Marks the recovery code with the given hash as used, so it can never be
     * presented again.
     *
     * @param user       the user the code belongs to
     * @param normalized the normalized plaintext code
     * @return {@code true} if an unused code with that hash existed and was
     *         consumed
     */
    private boolean consumeRecoveryCode(User user, String normalized) {
        return recoveryCodeRepository
                .findByUserAndCodeHashAndUsedAtIsNull(user, AuthTokens.sha256Hex(normalized))
                .map(code -> {
                    code.setUsedAt(LocalDateTime.now(clock));
                    recoveryCodeRepository.save(code);
                    log.info("Recovery code consumed for user {}", user.getId());
                    return true;
                })
                .orElse(false);
    }

    /**
     * Generates one random recovery code in {@code XXXX-XXXX} format from the
     * ambiguity-free alphabet.
     *
     * @return the plaintext code, hashed before storage
     */
    private String generateRecoveryCode() {
        StringBuilder builder = new StringBuilder(RECOVERY_CODE_LENGTH);
        for (int i = 0; i < RECOVERY_CODE_LENGTH; i++) {
            builder.append(RECOVERY_CODE_ALPHABET.charAt(random.nextInt(RECOVERY_CODE_ALPHABET.length())));
        }
        String plain = builder.toString();
        return plain.substring(0, 4) + "-" + plain.substring(4);
    }

    /**
     * Uppercases a code and strips spaces and dashes, so {@code 123 456},
     * {@code 123-456} and {@code abcd-efgh} all verify.
     *
     * @param code the raw user input; may be {@code null}
     * @return the normalized code, never {@code null}
     */
    static String normalizeCode(String code) {
        if (code == null) {
            return "";
        }
        return code.trim().replace(" ", "").replace("-", "").toUpperCase(Locale.ROOT);
    }

    /**
     * Builds the {@code otpauth://totp/} enrolment URI that authenticator apps
     * parse from the QR code or manual entry.
     *
     * @param email         the account the secret belongs to
     * @param encodedSecret the Base32 secret
     * @return the URI with issuer, algorithm, digit count and period
     */
    private String buildOtpauthUri(String email, String encodedSecret) {
        String label = URLEncoder.encode(ISSUER + ":" + email, StandardCharsets.UTF_8);
        return "otpauth://totp/" + label
                + "?secret=" + encodedSecret
                + "&issuer=" + URLEncoder.encode(ISSUER, StandardCharsets.UTF_8)
                + "&algorithm=SHA1&digits=" + TOTP_DIGITS
                + "&period=" + TOTP_PERIOD.toSeconds();
    }

    /**
     * Renders a QR code for the {@code otpauth://} URI as a standalone SVG
     * string (quiet zone of four modules, black on white).
     */
    private String toSvg(String content) {
        QrCode qr = QrCode.encodeText(content, QrCode.Ecc.MEDIUM);
        int size = qr.size + 8;
        StringBuilder svg = new StringBuilder()
                .append("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 ")
                .append(size).append(' ').append(size)
                .append("\" shape-rendering=\"crispEdges\">")
                .append("<rect width=\"100%\" height=\"100%\" fill=\"white\"/>");
        for (int y = 0; y < qr.size; y++) {
            for (int x = 0; x < qr.size; x++) {
                if (qr.getModule(x, y)) {
                    svg.append("<rect x=\"").append(x + 4).append("\" y=\"").append(y + 4)
                            .append("\" width=\"1\" height=\"1\"/>");
                }
            }
        }
        return svg.append("</svg>").toString();
    }

    /**
     * Lazily builds the cipher from the configured key. The key is validated
     * at startup, so a construction failure here would only be reachable
     * through a programming error.
     *
     * @return the shared AES-256-GCM cipher
     */
    private SecretCipher cipher() {
        SecretCipher local = cipher;
        if (local == null) {
            synchronized (this) {
                local = cipher;
                if (local == null) {
                    local = new SecretCipher(appProperties.getTotp().getEncryptionKey());
                    cipher = local;
                }
            }
        }
        return local;
    }

    /**
     * Rejects two-factor operations while the server has no encryption key.
     *
     * @throws TotpUnavailableException when 2FA is not available
     */
    private void requireAvailable() {
        if (!isAvailable()) {
            throw new TotpUnavailableException(Messages.get("error.totp.unavailable"));
        }
    }

    /**
     * Constant-time string comparison so verification timing does not leak
     * how many leading characters of a code matched.
     */
    private static final class MessageDigestEquals {

        private MessageDigestEquals() {
        }

        static boolean equalsConstantTime(String a, String b) {
            return java.security.MessageDigest.isEqual(
                    a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
        }
    }
}
