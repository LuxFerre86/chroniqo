package com.luxferre.chroniqo.service.security;

/**
 * Two-factor authentication is already active; a setup cannot be started or
 * confirmed twice.
 *
 * @author Luxferre86
 * @since 23.12.2026
 */
public class TotpAlreadyEnabledException extends RuntimeException {

    public TotpAlreadyEnabledException(String message) {
        super(message);
    }
}
