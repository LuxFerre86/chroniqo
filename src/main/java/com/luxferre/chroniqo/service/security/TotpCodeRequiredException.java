package com.luxferre.chroniqo.service.security;

/**
 * A second-factor code is required but was not supplied with a request that
 * needs one (password change, account deletion, disabling 2FA) while 2FA is
 * active.
 *
 * @author Luxferre86
 * @since 23.12.2026
 */
public class TotpCodeRequiredException extends RuntimeException {

    public TotpCodeRequiredException(String message) {
        super(message);
    }
}
