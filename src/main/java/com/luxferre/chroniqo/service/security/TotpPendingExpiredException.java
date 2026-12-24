package com.luxferre.chroniqo.service.security;

/**
 * The two-factor login's pending state is missing, expired or was dropped
 * after too many wrong codes. The user must repeat the full login.
 *
 * @author Luxferre86
 * @since 23.12.2026
 */
public class TotpPendingExpiredException extends RuntimeException {

    public TotpPendingExpiredException(String message) {
        super(message);
    }
}
