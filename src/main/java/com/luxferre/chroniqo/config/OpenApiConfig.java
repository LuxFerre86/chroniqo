package com.luxferre.chroniqo.config;

import java.util.Arrays;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/**
 * Metadata for the OpenAPI contract served at {@code /v3/api-docs} (DEV-1).
 *
 * <p>The spec is the source of truth for the frontend type generation; the
 * Swagger UI is only available in the dev profile.
 *
 * @author Luxferre86
 * @since 24.12.2026
 */
@Configuration
@RequiredArgsConstructor
@Slf4j
public class OpenApiConfig {

    /** Fallback spec version when no application version is configured. */
    private static final String DEFAULT_VERSION = "dev";

    /** The local development profile that enables the Swagger UI. */
    private static final String DEV_PROFILE = "dev";

    /** Typed application properties supplying the documented version. */
    private final AppProperties appProperties;

    /** The environment, used to detect an active development profile. */
    private final Environment environment;

    /**
     * Warns at startup when the dev profile is active. Production runs with
     * no profile at all, so a stray {@code dev} in a production environment
     * surfaces in the logs instead of silently enabling the Swagger UI.
     */
    @PostConstruct
    public void warnWhenDevProfileIsActive() {
        if (Arrays.asList(environment.getActiveProfiles()).contains(DEV_PROFILE)) {
            log.warn("Spring profile '{}' is active: the Swagger UI is enabled and the Content-Security-Policy"
                    + " is relaxed. Never run production with this profile.", DEV_PROFILE);
        }
    }

    /**
     * Builds the API-level metadata (title, description, version) that
     * springdoc places into the {@code info} section of the generated spec.
     *
     * @return the OpenAPI metadata
     */
    @Bean
    OpenAPI openApi() {
        String version = appProperties.getVersion();
        return new OpenAPI().info(new Info()
                .title("Chroniqo API")
                .description("REST API of the self-hosted time tracking app. "
                        + "Session-cookie authenticated; mutating requests need the X-XSRF-TOKEN header.")
                .version(version != null && !version.isBlank() ? version : DEFAULT_VERSION));
    }
}
