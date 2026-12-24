package com.luxferre.chroniqo.service.security;

/**
 * Two-factor authentication is not available because the server has no
 * encryption key configured ({@code TOTP_ENCRYPTION_KEY}). The UI hides the
 * feature in this state; direct API calls are rejected as well.
 *
 * @author Luxferre86
 * @since 23.12.2026
 */
public class TotpUnavailableException extends RuntimeException {

    public TotpUnavailableException(String message) {
        super(message);
    }
}
