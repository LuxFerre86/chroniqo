package com.luxferre.chroniqo.service.security;

/**
 * A supplied second-factor code is wrong. The same exception covers a wrong
 * TOTP code and an unknown or already used recovery code, so callers cannot
 * distinguish the two.
 *
 * @author Luxferre86
 * @since 23.12.2026
 */
public class TotpCodeInvalidException extends RuntimeException {

    public TotpCodeInvalidException(String message) {
        super(message);
    }
}
