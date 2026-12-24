package com.luxferre.chroniqo.config;

import jakarta.annotation.PostConstruct;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.NestedConfigurationProperty;
import org.springframework.boot.context.properties.bind.Name;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.ClassUtils;
import org.springframework.validation.annotation.Validated;

/**
 * Typed configuration properties bound to the {@code app.*} namespace in
 * {@code application.yaml}.
 *
 * <p>All required properties are validated with Bean Validation at startup;
 * a missing or blank value will prevent the application from starting.
 * Current values are logged via {@link PostConstruct} for
 * easier diagnostics.
 *
 * @author Luxferre86
 * @since 23.02.2026
 */
@Configuration
@ConfigurationProperties(prefix = "app")
@Getter
@Setter
@Slf4j
@Validated
public class AppProperties {

    @NotBlank
    private String baseUrl;
    private String name;
    private String version;

    /**
     * Content-Security-Policy header value sent with every response. When
     * unset, {@code SecurityConfig} applies its built-in production default;
     * the dev profile relaxes {@code script-src} for the Swagger UI.
     */
    private String contentSecurityPolicy;

    @NestedConfigurationProperty
    @Name("registration")
    private RegistrationProperties registrationProperties;
    @NestedConfigurationProperty
    private PushProperties push = new PushProperties();
    @NestedConfigurationProperty
    private TotpProperties totp = new TotpProperties();

    /**
     * Logs the resolved property values at startup for diagnostics.
     */
    @PostConstruct
    public void log() {
        log.info("### {} ###", ClassUtils.getUserClass(getClass()).getSimpleName());
        log.info("# base-url: {}", baseUrl);
        log.info("# name: {}", name);
        log.info("# registration.enabled: {}", registrationProperties.isEnabled());
        log.info("# push.enabled: {}", push.isConfigured());
        log.info("# totp.enabled: {}", totp.isConfigured());
        log.info("# version: {}", version);
        log.info("### {} ###", ClassUtils.getUserClass(getClass()).getSimpleName());
    }

    @Data
    public static class RegistrationProperties {
        private boolean enabled;
    }

    /**
     * VAPID configuration for Web Push. Push reminders are available only
     * when the key pair is configured.
     */
    @Data
    public static class PushProperties {
        private String vapidPublicKey;
        private String vapidPrivateKey;
        private String subject;

        public boolean isConfigured() {
            return notBlank(vapidPublicKey) && notBlank(vapidPrivateKey) && notBlank(subject);
        }

        private static boolean notBlank(String value) {
            return value != null && !value.isBlank();
        }
    }

    /**
     * Two-factor authentication (TOTP, AUTH-2) configuration. The feature is
     * available only when the encryption key for the stored TOTP secrets is
     * configured; without it the app runs normally and 2FA is hidden.
     */
    @Data
    public static class TotpProperties {
        private String encryptionKey;

        /**
         * Whether the pending-cookie of the two-factor login carries the
         * {@code Secure} flag; enabled by default so the cookie is never
         * leaked over plain HTTP behind a reverse proxy.
         */
        private boolean secureCookie = true;

        public boolean isConfigured() {
            return notBlank(encryptionKey);
        }

        private static boolean notBlank(String value) {
            return value != null && !value.isBlank();
        }
    }
}
