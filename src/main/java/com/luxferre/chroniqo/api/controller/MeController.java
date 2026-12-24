package com.luxferre.chroniqo.api.controller;

import com.luxferre.chroniqo.api.dto.ChangePasswordRequest;
import com.luxferre.chroniqo.api.dto.DeleteAccountRequest;
import com.luxferre.chroniqo.api.dto.DeviceResponse;
import com.luxferre.chroniqo.api.dto.TotpDisableRequest;
import com.luxferre.chroniqo.api.dto.TotpEnableRequest;
import com.luxferre.chroniqo.api.dto.TotpEnabledResponse;
import com.luxferre.chroniqo.api.dto.TotpSetupResponse;
import com.luxferre.chroniqo.api.dto.UpdateProfileRequest;
import com.luxferre.chroniqo.api.dto.UserProfileResponse;
import com.luxferre.chroniqo.config.PersistentDeviceRememberMeServices;
import com.luxferre.chroniqo.model.User;
import com.luxferre.chroniqo.service.EmailService;
import com.luxferre.chroniqo.service.security.DeviceSessionManager;
import com.luxferre.chroniqo.service.security.TotpService;
import com.luxferre.chroniqo.service.user.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Endpoints for the authenticated user's own profile and account.
 *
 * @author Luxferre86
 * @since 14.11.2026
 */
@RestController
@RequestMapping("/api/me")
@RequiredArgsConstructor
public class MeController {

    private final UserService userService;
    private final ProfileValidator profileValidator;
    private final PersistentDeviceRememberMeServices rememberMeServices;
    private final DeviceSessionManager deviceSessionManager;
    private final TotpService totpService;
    private final EmailService emailService;

    /**
     * Returns the profile of the authenticated user.
     *
     * @return the user profile
     */
    @GetMapping
    public UserProfileResponse me() {
        return UserProfileResponse.of(userService.getCurrentUser());
    }

    /**
     * Updates the profile of the authenticated user.
     *
     * @param request the new profile data
     * @return the updated profile
     */
    @PutMapping
    public UserProfileResponse updateProfile(@Valid @RequestBody UpdateProfileRequest request) {
        User user = userService.getCurrentUser();
        String countryCode = profileValidator.normalizeCountry(request.countryCode());
        String subdivisionCode = profileValidator.normalizeSubdivision(countryCode, request.subdivisionCode());
        userService.updateProfile(
                user.getEmail(),
                request.firstName().trim(),
                request.lastName().trim(),
                request.weeklyTargetHours(),
                request.workingDays(),
                countryCode,
                subdivisionCode);
        if (request.language() != null) {
            userService.updateLanguage(user.getEmail(), request.language());
        }
        return UserProfileResponse.of(userService.getCurrentUser());
    }

    /**
     * Changes the password of the authenticated user. All other devices are
     * revoked: their remember-me tokens are deleted and their sessions
     * invalidated, while the device performing the change stays logged in.
     *
     * @param request current and new password
     * @param httpRequest the current request, identifying the current device
     */
    @PutMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@Valid @RequestBody ChangePasswordRequest request,
                               HttpServletRequest httpRequest) {
        User user = userService.getCurrentUser();
        userService.changePassword(user.getEmail(), request.currentPassword(), request.newPassword(),
                request.totpCode(), httpRequest);
    }

    // ----- two-factor authentication (AUTH-2) --------------------------------

    /**
     * Starts the two-factor setup: generates a fresh TOTP secret, stores it
     * encrypted and returns the QR code (SVG), the {@code otpauth://} URI and
     * the secret for manual entry. The secret is not active until
     * {@code POST /api/me/totp/enable} confirms it.
     *
     * @return the setup material for the authenticator app
     */
    @PostMapping("/totp/setup")
    public TotpSetupResponse startTotpSetup() {
        return totpService.beginSetup(userService.getCurrentUser());
    }

    /**
     * Activates the second factor with a valid code from the authenticator
     * app and returns the ten recovery codes exactly once.
     *
     * @param request the current TOTP code
     * @return the single-use recovery codes
     */
    @PostMapping("/totp/enable")
    public TotpEnabledResponse enableTotp(@Valid @RequestBody TotpEnableRequest request) {
        User user = userService.getCurrentUser();
        java.util.List<String> recoveryCodes = totpService.confirmEnable(user, request.code());
        emailService.sendTwoFactorEnabledEmail(user);
        return new TotpEnabledResponse(recoveryCodes);
    }

    /**
     * Deactivates two-factor authentication. Requires the current password
     * and a valid second-factor code, and revokes all other devices so a
     * hijacked session cannot quietly weaken the account's protection.
     *
     * @param request password and second-factor code
     * @param httpRequest the current request, identifying the current device
     */
    @PostMapping("/totp/disable")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void disableTotp(@Valid @RequestBody TotpDisableRequest request,
                            HttpServletRequest httpRequest) {
        User user = userService.getCurrentUser();
        userService.disableTwoFactor(user.getEmail(), request.password(), request.code());
        deviceSessionManager.revokeOtherDevices(user, httpRequest);
        emailService.sendTwoFactorDisabledEmail(user);
    }

    /**
     * Lists the remember-me devices of the authenticated user, newest first.
     * The device that performed this request is flagged current.
     *
     * @param httpRequest the current request
     * @return the device list
     */
    @GetMapping("/devices")
    public List<DeviceResponse> devices(HttpServletRequest httpRequest) {
        return deviceSessionManager.listDevices(userService.getCurrentUser(), httpRequest);
    }

    /**
     * Logs the user out everywhere: all remember-me tokens except the one of
     * the current device are deleted and all sessions except the current one
     * are invalidated.
     *
     * @param httpRequest the current request, identifying the current device
     */
    @DeleteMapping("/devices")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logoutEverywhere(HttpServletRequest httpRequest) {
        deviceSessionManager.revokeOtherDevices(userService.getCurrentUser(), httpRequest);
    }

    /**
     * Permanently deletes the account of the authenticated user including all
     * time entries and absences, then terminates the session.
     *
     * @param request the current password as confirmation
     * @param httpRequest  the current request
     * @param httpResponse the current response
     */
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAccount(@Valid @RequestBody DeleteAccountRequest request,
                              HttpServletRequest httpRequest,
                              HttpServletResponse httpResponse) {
        userService.deleteCurrentUserAccount(request.password(), request.totpCode());
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        rememberMeServices.logout(httpRequest, httpResponse, authentication);
        new SecurityContextLogoutHandler().logout(httpRequest, httpResponse, authentication);
    }
}
