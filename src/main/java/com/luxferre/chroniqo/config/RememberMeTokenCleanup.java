package com.luxferre.chroniqo.config;

import com.luxferre.chroniqo.service.security.RememberMeTokenService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * Removes expired remember-me token rows once a day. The remember-me
 * services already deny authentication for expired tokens; Spring does not
 * delete those rows itself, so this is the periodic cleanup the persistent
 * token approach requires.
 *
 * @author Luxferre86
 * @since 23.12.2026
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class RememberMeTokenCleanup {

    private final RememberMeTokenService tokenService;
    private final RememberMeProperties rememberMeProperties;
    private final Clock clock;

    /**
     * Deletes all token rows whose last use is older than the configured
     * remember-me validity.
     */
    @Scheduled(cron = "0 30 4 * * *")
    public void deleteExpiredTokens() {
        long validitySeconds = rememberMeProperties.getValidity().getSeconds();
        LocalDateTime cutoff = LocalDateTime.now(clock).minusSeconds(validitySeconds);
        long removed = tokenService.deleteExpiredBefore(cutoff);
        if (removed > 0) {
            log.info("Expired remember-me tokens cleaned up: {}", removed);
        }
    }
}
