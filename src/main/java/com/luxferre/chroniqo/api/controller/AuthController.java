package com.luxferre.chroniqo.api.controller;

import com.luxferre.chroniqo.i18n.Messages;
import com.luxferre.chroniqo.api.dto.PasswordResetConfirmRequest;
import com.luxferre.chroniqo.api.dto.PasswordResetRequestRequest;
import com.luxferre.chroniqo.api.dto.RegisterRequest;
import com.luxferre.chroniqo.api.dto.ResendVerificationRequest;
import com.luxferre.chroniqo.api.dto.TwoFactorVerifyRequest;
import com.luxferre.chroniqo.api.dto.VerifyEmailRequest;
import com.luxferre.chroniqo.api.dto.VerifyEmailResponse;
import com.luxferre.chroniqo.dto.UserRegistrationRequest;
import com.luxferre.chroniqo.service.security.TotpCodeInvalidException;
import com.luxferre.chroniqo.service.security.TotpPendingExpiredException;
import com.luxferre.chroniqo.service.security.TwoFactorLoginService;
import com.luxferre.chroniqo.service.user.EmailAlreadyRegisteredException;
import com.luxferre.chroniqo.service.user.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public account lifecycle endpoints: registration, email verification and
 * password reset. Login and logout are handled by Spring Security
 * ({@code POST /api/auth/login}, {@code POST /api/auth/logout}).
 *
 * @author Luxferre86
 * @since 14.11.2026
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserService userService;
    private final ProfileValidator profileValidator;
    private final TwoFactorLoginService twoFactorLoginService;

    /**
     * Registers a new, not yet verified account and sends the verification email.
     * An already registered email address is answered exactly like a successful
     * registration so that callers cannot find out which addresses exist.
     *
     * @param request the registration data
     */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public void register(@Valid @RequestBody RegisterRequest request) {
        String countryCode = profileValidator.normalizeCountry(request.countryCode());
        String subdivisionCode = profileValidator.normalizeSubdivision(countryCode, request.subdivisionCode());
        try {
            userService.register(new UserRegistrationRequest(
                    request.email().trim(),
                    request.password(),
                    request.firstName().trim(),
                    request.lastName().trim(),
                    request.weeklyTargetHours(),
                    countryCode,
                    subdivisionCode,
                    request.language()));
        } catch (EmailAlreadyRegisteredException ignored) {
            // Answer exactly like a successful registration so registered emails cannot be enumerated.
        }
    }

    /**
     * Verifies an email address using the token from the verification link. On
     * success the user is logged in automatically if possible.
     *
     * @param request the verification token
     * @return the verification outcome
     */
    @PostMapping("/verify-email")
    public VerifyEmailResponse verifyEmail(@Valid @RequestBody VerifyEmailRequest request) {
        return new VerifyEmailResponse(userService.verifyEmail(request.token()));
    }

    /**
     * Re-sends the verification email for a not yet verified account. Always
     * answers {@code 202} so that callers cannot find out which email addresses
     * are registered or already verified.
     *
     * @param request the account email
     */
    @PostMapping("/verification-email/resend")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void resendVerificationEmail(@Valid @RequestBody ResendVerificationRequest request) {
        userService.resendVerificationEmail(request.email().trim());
    }

    /**
     * Requests a password-reset email. Always answers {@code 202} so that
     * callers cannot find out which email addresses are registered.
     *
     * @param request the account email
     */
    @PostMapping("/password-reset/request")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void requestPasswordReset(@Valid @RequestBody PasswordResetRequestRequest request) {
        userService.requestPasswordReset(request.email().trim());
    }

    /**
     * Completes a two-factor login (AUTH-2): verifies the second-factor code
     * for the pending login of the current request and establishes the
     * session. A wrong code is answered exactly like an expired pending login
     * would be after too many attempts, so pending states cannot be probed.
     *
     * @param request  the second-factor code
     * @param httpRequest  the current request (pending cookie)
     * @param httpResponse the current response (pending cookie)
     * @return {@code 204} on success, {@code 401} with a stable code on failure
     */
    @PostMapping("/2fa/verify")
    public ResponseEntity<Object> verifyTwoFactor(@Valid @RequestBody TwoFactorVerifyRequest request,
                                                  HttpServletRequest httpRequest,
                                                  HttpServletResponse httpResponse) {
        try {
            twoFactorLoginService.verifyAndEstablishSession(httpRequest, httpResponse, request.code());
            return ResponseEntity.noContent().build();
        } catch (TotpCodeInvalidException e) {
            return twoFactorProblem(HttpStatus.UNAUTHORIZED, "TOTP_INVALID", e.getMessage());
        } catch (TotpPendingExpiredException e) {
            return twoFactorProblem(HttpStatus.UNAUTHORIZED, "TOTP_PENDING_EXPIRED", e.getMessage());
        }
    }

    /**
     * Builds the RFC 9457 problem response for a rejected two-factor
     * verification.
     *
     * @param status the HTTP status of the response
     * @param code   the stable machine-readable error code
     * @param detail the human-readable, localized detail message
     * @return the problem response
     */
    private ResponseEntity<Object> twoFactorProblem(HttpStatus status, String code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setProperty("code", code);
        return ResponseEntity.status(status).body(problem);
    }

    /**
     * Sets a new password using the token from the reset email.
     *
     * @param request token and new password
     * @return {@code 204} on success, {@code 400} if the token is invalid or expired
     */
    @PostMapping("/password-reset/confirm")
    public org.springframework.http.ResponseEntity<Object> confirmPasswordReset(@Valid @RequestBody PasswordResetConfirmRequest request) {
        if (userService.resetPassword(request.token(), request.newPassword())) {
            return org.springframework.http.ResponseEntity.noContent().build();
        }
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                Messages.get("error.reset.invalid"));
        problem.setProperty("code", "INVALID_TOKEN");
        return org.springframework.http.ResponseEntity.badRequest().body(problem);
    }
}
