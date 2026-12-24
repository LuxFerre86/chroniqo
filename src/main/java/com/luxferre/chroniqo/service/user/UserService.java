package com.luxferre.chroniqo.service.user;

import com.luxferre.chroniqo.config.AppProperties;
import com.luxferre.chroniqo.config.DefaultUserDetailsService;
import com.luxferre.chroniqo.dto.UserRegistrationRequest;
import com.luxferre.chroniqo.i18n.Messages;
import com.luxferre.chroniqo.model.User;
import com.luxferre.chroniqo.repository.AbsenceRepository;
import com.luxferre.chroniqo.repository.TimeEntryRepository;
import com.luxferre.chroniqo.repository.CustomHolidayRepository;
import com.luxferre.chroniqo.repository.PushSubscriptionRepository;
import com.luxferre.chroniqo.repository.RecoveryCodeRepository;
import com.luxferre.chroniqo.repository.ReminderSettingsRepository;
import com.luxferre.chroniqo.repository.UserRepository;
import com.luxferre.chroniqo.repository.VacationEntitlementRepository;
import com.luxferre.chroniqo.service.EmailService;
import com.luxferre.chroniqo.service.RegistrationDisabledException;
import com.luxferre.chroniqo.service.security.DeviceSessionManager;
import com.luxferre.chroniqo.service.security.TotpCodeInvalidException;
import com.luxferre.chroniqo.service.security.TotpCodeRequiredException;
import com.luxferre.chroniqo.service.security.TotpService;
import com.luxferre.chroniqo.util.AuthTokens;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;


/**
 * Core service for user account management: registration, email verification,
 * password management, and profile updates.
 *
 * <p>Registration creates an inactive account and sends a time-limited
 * verification email. Password reset follows the same token-based pattern with
 * a one-hour expiry. After successful email verification an auto-login is
 * attempted via {@link #autoLogin(User)}; if the HTTP session cannot be
 * established the caller receives
 * {@link EmailVerificationResult#VERIFIED_LOGIN_REQUIRED} and is expected to
 * redirect to the login page.
 *
 * @author Luxferre86
 * @since 22.02.2026
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class UserService {

    private static final int VERIFICATION_TOKEN_VALIDITY_HOURS = 24;
    static final int VERIFICATION_RESEND_COOLDOWN_SECONDS = 60;
    private static final int RESET_TOKEN_VALIDITY_HOURS = 1;
    static final int RESET_REQUEST_COOLDOWN_SECONDS = 60;

    private final DefaultUserDetailsService userDetailsService;
    private final EmailService emailService;
    private final PasswordEncoder passwordEncoder;
    private final UserRepository userRepository;
    private final TimeEntryRepository timeEntryRepository;
    private final AbsenceRepository absenceRepository;
    private final VacationEntitlementRepository vacationEntitlementRepository;
    private final CustomHolidayRepository customHolidayRepository;
    private final PushSubscriptionRepository pushSubscriptionRepository;
    private final ReminderSettingsRepository reminderSettingsRepository;
    private final RecoveryCodeRepository recoveryCodeRepository;
    private final DeviceSessionManager deviceSessionManager;
    private final TotpService totpService;
    private final AppProperties appProperties;

    /**
     * Returns whether two-factor authentication is active for the given
     * account.
     *
     * @param email the email address to check
     * @return {@code true} if the account requires a second factor
     */
    @Transactional(readOnly = true)
    public boolean isTwoFactorEnabled(String email) {
        return userRepository.findByEmail(email)
                .map(User::isTotpEnabled)
                .orElse(false);
    }

    /**
     * Returns the currently authenticated user by resolving the email from the
     * {@link SecurityContextHolder}.
     *
     * @return the authenticated {@link User}
     * @throws UserNotFoundException if no authenticated user can be determined
     */
    public User getCurrentUser() throws UserNotFoundException {
        return userDetailsService.getUsernameFromContext()
                .flatMap(userRepository::findByEmail)
                .orElseThrow(() -> new UserNotFoundException(
                        Messages.get("error.user.unknown")));
    }

    /**
     * Registers a new user account.
     *
     * <p>Creates the account in a disabled state and sends an email-verification
     * message. The account is only activated once the user clicks the
     * verification link.
     *
     * @param request the registration request containing profile, password, and
     *                optional holiday-configuration fields
     * @return the persisted, not-yet-enabled {@link User}
     * @throws RegistrationDisabledException if registration is globally disabled
     * @throws EmailAlreadyRegisteredException if the email address is already
     *                                         registered
     */
    @Transactional
    public User register(UserRegistrationRequest request) {
        if (!appProperties.getRegistrationProperties().isEnabled()) {
            log.warn("User registration rejected: registration disabled");
            throw new RegistrationDisabledException(
                    Messages.get("error.registration.disabled"));
        }

        if (userRepository.findByEmail(request.email()).isPresent()) {
            log.warn("User registration rejected: email already registered: {}", request.email());
            // Hash anyway so the response time does not reveal that the email exists.
            passwordEncoder.encode(request.password());
            throw new EmailAlreadyRegisteredException(Messages.get("error.email.registered"));
        }

        log.info("User registration initiated for email: {}", request.email());

        User user = new User();
        user.setEmail(request.email());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setFirstName(request.firstName());
        user.setLastName(request.lastName());
        user.setWeeklyTargetHours(request.weeklyTargetHours());
        user.setCountryCode(request.countryCode());
        user.setSubdivisionCode(request.subdivisionCode());
        user.setLanguage(Messages.normalizeLanguage(request.language()));
        user.setEnabled(false);
        String verificationToken = AuthTokens.newToken();
        user.setVerificationTokenHash(AuthTokens.sha256Hex(verificationToken));
        user.setVerificationTokenExpiryDate(LocalDateTime.now().plusHours(VERIFICATION_TOKEN_VALIDITY_HOURS));

        user = userRepository.save(user);
        emailService.sendVerificationEmail(user, verificationToken);
        log.info("User registration completed for email: {}", request.email());
        return user;
    }

    /**
     * Resets the user's password if the supplied token is valid and not
     * expired. Every device of the user is revoked: all remember-me tokens
     * are deleted and all HTTP sessions are invalidated, because nobody can
     * be trusted to have kept the old credentials secret.
     *
     * @param token       the one-time reset token from the password-reset email
     * @param newPassword the plain-text replacement password
     * @return {@code true} on success; {@code false} if the token is unknown or
     *         expired
     */
    @Transactional
    public boolean resetPassword(String token, String newPassword) {
        Optional<User> userOpt = findByResetToken(token);
        if (userOpt.isEmpty()) {
            log.warn("Password reset failed: invalid token");
            return false;
        }

        User user = userOpt.get();
        if (user.getResetTokenExpiryDate().isBefore(LocalDateTime.now())) {
            log.warn("Password reset failed: expired token");
            return false;
        }

        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.setResetTokenHash(null);
        user.setResetTokenExpiryDate(null);
        userRepository.save(user);
        deviceSessionManager.revokeAll(user);
        log.info("Password reset successful");
        return true;
    }

    /**
     * Verifies the email address identified by {@code token} and attempts an
     * auto-login.
     *
     * @return {@link EmailVerificationResult#INVALID} if the token is unknown
     *         or expired, {@link EmailVerificationResult#VERIFIED_LOGGED_IN} if
     *         the session was established, or
     *         {@link EmailVerificationResult#VERIFIED_LOGIN_REQUIRED} if the
     *         token is valid but the session could not be persisted.
     */
    @Transactional
    public EmailVerificationResult verifyEmail(String token) {
        Optional<User> userOpt = findByVerificationToken(token);
        if (userOpt.isEmpty()) {
            log.warn("Email verification failed: invalid token");
            return EmailVerificationResult.INVALID;
        }

        User user = userOpt.get();
        if (user.getVerificationTokenExpiryDate().isBefore(LocalDateTime.now())) {
            log.warn("Email verification failed: expired token");
            return EmailVerificationResult.INVALID;
        }

        user.setEnabled(true);
        user.setVerificationTokenHash(null);
        user.setVerificationTokenExpiryDate(null);
        userRepository.save(user);

        boolean sessionEstablished = autoLogin(user);
        log.info("Email verification successful");
        return sessionEstablished
                ? EmailVerificationResult.VERIFIED_LOGGED_IN
                : EmailVerificationResult.VERIFIED_LOGIN_REQUIRED;
    }

    /**
     * Issues a fresh verification token (invalidating the previous one) and
     * re-sends the verification email.
     *
     * <p>Silently does nothing when the address is unknown or already verified,
     * and when a verification email was sent less than
     * {@value #VERIFICATION_RESEND_COOLDOWN_SECONDS} seconds ago, so that
     * callers can neither enumerate accounts nor flood a mailbox.
     *
     * @param email the address the verification email should be sent to
     */
    @Transactional
    public void resendVerificationEmail(String email) {
        Optional<User> userOpt = userRepository.findByEmail(email);
        if (userOpt.isEmpty()) return;

        User user = userOpt.get();
        if (user.isEnabled()) return;

        LocalDateTime lastSentAt = user.getVerificationTokenExpiryDate() == null
                ? null
                : user.getVerificationTokenExpiryDate().minusHours(VERIFICATION_TOKEN_VALIDITY_HOURS);
        if (lastSentAt != null && lastSentAt.plusSeconds(VERIFICATION_RESEND_COOLDOWN_SECONDS).isAfter(LocalDateTime.now())) {
            log.info("Verification email resend skipped: cooldown active");
            return;
        }

        String verificationToken = AuthTokens.newToken();
        user.setVerificationTokenHash(AuthTokens.sha256Hex(verificationToken));
        user.setVerificationTokenExpiryDate(LocalDateTime.now().plusHours(VERIFICATION_TOKEN_VALIDITY_HOURS));
        userRepository.save(user);
        emailService.sendVerificationEmail(user, verificationToken);
        log.info("Verification email re-sent");
    }

    /**
     * Generates a password-reset token and sends a reset-link email.
     *
     * <p>Silently does nothing when the email address is not registered, to
     * avoid leaking information about which addresses exist in the system.
     * When a reset email was sent less than
     * {@value #RESET_REQUEST_COOLDOWN_SECONDS} seconds ago, the request is
     * silently skipped as well (no new token, no email), so that a known
     * address cannot be flooded with mails and the pending reset link stays
     * valid. The last-sent time is derived from the pending token expiry, so
     * no dedicated column is needed.
     *
     * @param email the email address that requested a password reset
     */
    @Transactional
    public void requestPasswordReset(String email) {
        Optional<User> userOpt = userRepository.findByEmail(email);
        if (userOpt.isEmpty()) return;

        User user = userOpt.get();
        LocalDateTime lastSentAt = user.getResetTokenExpiryDate() == null
                ? null
                : user.getResetTokenExpiryDate().minusHours(RESET_TOKEN_VALIDITY_HOURS);
        if (lastSentAt != null && lastSentAt.plusSeconds(RESET_REQUEST_COOLDOWN_SECONDS).isAfter(LocalDateTime.now())) {
            log.info("Password reset email skipped: cooldown active");
            return;
        }

        String resetToken = AuthTokens.newToken();
        user.setResetTokenHash(AuthTokens.sha256Hex(resetToken));
        user.setResetTokenExpiryDate(LocalDateTime.now().plusHours(RESET_TOKEN_VALIDITY_HOURS));
        userRepository.save(user);
        emailService.sendPasswordResetEmail(user, resetToken);
        log.info("Password reset requested for email: {}", email);
    }

    /**
     * Looks up the user owning the given password-reset token. The token is
     * hashed before the lookup because only hashes are stored.
     *
     * @param token the plaintext token from the reset email; may be
     *              {@code null} or blank
     * @return the matching user, or empty if the token is unknown
     */
    private Optional<User> findByResetToken(String token) {
        String tokenHash = AuthTokens.sha256Hex(token);
        if (tokenHash == null) {
            return Optional.empty();
        }
        return userRepository.findByResetTokenHash(tokenHash);
    }

    /**
     * Looks up the user owning the given email-verification token. The token
     * is hashed before the lookup because only hashes are stored.
     *
     * @param token the plaintext token from the verification email; may be
     *              {@code null} or blank
     * @return the matching user, or empty if the token is unknown
     */
    private Optional<User> findByVerificationToken(String token) {
        String tokenHash = AuthTokens.sha256Hex(token);
        if (tokenHash == null) {
            return Optional.empty();
        }
        return userRepository.findByVerificationTokenHash(tokenHash);
    }

    /**
     * Updates the user's display name, weekly working-hour target, working
     * days, country, and subdivision for public holiday resolution.
     *
     * @param email             the email that identifies the user to update
     * @param firstName         the new first name
     * @param lastName          the new last name
     * @param weeklyTargetHours the new weekly target in hours (0–80)
     * @param workingDays       the new set of working days; must not be null or
     *                          empty
     * @param countryCode       ISO 3166-1 alpha-2 code; {@code null} disables
     *                          automatic holiday detection
     * @param subdivisionCode   full ISO 3166-2 code; {@code null} for
     *                          nationwide holidays only
     * @throws IllegalArgumentException if the user is not found,
     *         {@code weeklyTargetHours} is outside [0, 80], or
     *         {@code workingDays} is null or empty
     */
    @Transactional
    public void updateLanguage(String email, String language) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException(Messages.get("error.user.notFound")));
        user.setLanguage(Messages.normalizeLanguage(language));
        userRepository.save(user);
    }

    public void updateProfile(String email, String firstName, String lastName,
                              BigDecimal weeklyTargetHours, Set<DayOfWeek> workingDays,
                              String countryCode, String subdivisionCode) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException(Messages.get("error.user.notFound")));

        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setWeeklyTargetHours(weeklyTargetHours);
        user.setWorkingDays(workingDays);
        user.setCountryCode(countryCode);
        user.setSubdivisionCode(subdivisionCode);
        userRepository.save(user);

        log.info("User profile updated");
    }

    /**
     * Changes the password for an already-authenticated user. All other
     * devices of the user are revoked: their remember-me tokens are deleted
     * and their sessions invalidated, while the device performing the change
     * (identified by the current request) stays logged in.
     *
     * @param email       the email identifying the account to update
     * @param oldPassword the current plain-text password for verification
     * @param newPassword the desired new plain-text password
     * @param totpCode    a valid second-factor code when the account has 2FA
     *                    enabled (TOTP or recovery code); ignored otherwise
     * @param request     the current request, identifying the current device;
     *                    may be {@code null} to revoke every device
     * @throws IllegalArgumentException if the user is not found or
     *         {@code oldPassword} does not match the stored hash
     * @throws TotpCodeRequiredException if 2FA is active and no code was supplied
     * @throws TotpCodeInvalidException  if the supplied code is wrong
     */
    @Transactional
    public void changePassword(String email, String oldPassword,
                               String newPassword, String totpCode, HttpServletRequest request) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException(Messages.get("error.user.notFound")));

        if (!passwordEncoder.matches(oldPassword, user.getPasswordHash())) {
            throw new IllegalArgumentException(Messages.get("error.password.incorrect"));
        }
        verifySecondFactor(user, totpCode);

        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(user);
        deviceSessionManager.revokeOtherDevices(user, request);
        log.info("User password changed");
    }

    /**
     * Permanently deletes the currently authenticated user's account.
     *
     * <p>The current password must be supplied again to prevent accidental or
     * unauthorized self-deletion; with two-factor authentication active a
     * valid second-factor code is required as well. Related time entries and
     * absences are removed first so the user entity can be deleted safely
     * across all supported database setups.
     *
     * @param currentPassword the user's current plain-text password
     * @param totpCode        a valid second-factor code when the account has
     *                        2FA enabled (TOTP or recovery code); ignored otherwise
     * @throws IllegalArgumentException if the password does not match the
     *         authenticated user's stored password
     * @throws TotpCodeRequiredException if 2FA is active and no code was supplied
     * @throws TotpCodeInvalidException  if the supplied code is wrong
     * @throws UserNotFoundException if no authenticated user can be resolved
     */
    @Transactional
    public void deleteCurrentUserAccount(String currentPassword, String totpCode) {
        User user = getCurrentUser();

        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new IllegalArgumentException(Messages.get("error.password.incorrect"));
        }
        verifySecondFactor(user, totpCode);

        timeEntryRepository.deleteByUser(user);
        absenceRepository.deleteByUser(user);
        vacationEntitlementRepository.deleteByUser(user);
        customHolidayRepository.deleteByUser(user);
        pushSubscriptionRepository.deleteByUser(user);
        reminderSettingsRepository.deleteByUser(user);
        recoveryCodeRepository.deleteByUser(user);
        deviceSessionManager.revokeAll(user);
        userRepository.delete(user);
        userRepository.flush();
        log.info("User account deleted");
    }

    /**
     * Verifies the second factor for a critical action (password change,
     * account deletion, disabling 2FA). Without 2FA the code is not needed;
     * with 2FA it must be present and valid.
     *
     * @param user the user performing the action
     * @param code the supplied TOTP or recovery code
     * @throws TotpCodeRequiredException if 2FA is active and no code was supplied
     * @throws TotpCodeInvalidException  if the supplied code is wrong
     */
    private void verifySecondFactor(User user, String code) {
        if (!user.isTotpEnabled()) {
            return;
        }
        if (code == null || code.isBlank()) {
            throw new TotpCodeRequiredException(Messages.get("error.totp.codeRequired"));
        }
        if (!totpService.verifyCode(user, code)) {
            throw new TotpCodeInvalidException(Messages.get("error.totp.invalidCode"));
        }
    }

    /**
     * Disables two-factor authentication after verifying the current password
     * and a valid second-factor code, so neither a stolen password nor a
     * hijacked session alone can weaken the account's protection.
     *
     * @param email    the email identifying the account
     * @param password the current plain-text password for verification
     * @param code     a valid second-factor code (TOTP or recovery code)
     * @throws IllegalArgumentException if the user is unknown or the password
     *         does not match
     * @throws TotpCodeRequiredException if no code was supplied
     * @throws TotpCodeInvalidException  if the supplied code is wrong
     */
    @Transactional
    public void disableTwoFactor(String email, String password, String code) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException(Messages.get("error.user.notFound")));
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new IllegalArgumentException(Messages.get("error.password.incorrect"));
        }
        verifySecondFactor(user, code);
        totpService.disable(user);
        log.info("Two-factor authentication disabled via settings for user {}", user.getId());
    }

    /**
     * Records the current timestamp as the user's last-login time.
     * Silently does nothing when the email address is not found.
     *
     * @param email the email of the user who just authenticated
     */
    @Transactional
    public void updateLastLogin(String email) {
        userRepository.findByEmail(email).ifPresent(user -> {
            user.setLastLoginAt(LocalDateTime.now());
            userRepository.save(user);
        });
        log.info("User last login updated for email: {}", email);
    }

    /**
     * Auto-login after email verification.
     *
     * <p>Sets the authentication in the current thread's
     * {@link SecurityContextHolder} and, if a servlet request context is
     * available, persists it to the HTTP session.
     *
     * @return {@code true} if the session was successfully persisted;
     *         {@code false} if no request context was available
     */
    boolean autoLogin(User user) {
        UserDetails userDetails = userDetailsService.loadUserByUsername(
                user.getEmail());
        UsernamePasswordAuthenticationToken auth =
                UsernamePasswordAuthenticationToken.authenticated(
                        userDetails, null,
                        userDetails.getAuthorities());
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(auth);
        SecurityContextHolder.setContext(context);
        ServletRequestAttributes attr =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attr != null) {
            HttpServletRequest request = attr.getRequest();
            HttpSession session = request.getSession(true);
            if (!session.isNew()) {
                // Prevent session fixation: never keep a pre-existing session id after logging in.
                request.changeSessionId();
            }
            session.setAttribute(
                    HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
                    context);
            return true;
        }
        return false;
    }
}
