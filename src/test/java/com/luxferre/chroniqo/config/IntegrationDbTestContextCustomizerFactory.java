package com.luxferre.chroniqo.config;

import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.context.ContextConfigurationAttributes;
import org.springframework.test.context.ContextCustomizer;
import org.springframework.test.context.ContextCustomizerFactory;
import org.springframework.test.context.MergedContextConfiguration;

import java.util.List;

/**
 * Registers the per-context schema reset for the integration-db mode (Maven profile
 * {@code -Pintegration-db}): every Spring test context re-runs the full Flyway
 * migration set against a cleaned schema. This mirrors the create-drop reset that
 * the default H2 setup performs per context and keeps test contexts isolated from
 * each other on MariaDB.
 *
 * <p>No-op on H2 runs (marker property not set). Loaded via
 * {@code META-INF/spring.factories} (spring-test mechanism), so no test class needs
 * to reference it.</p>
 *
 * @author Luxferre86
 * @since 24.12.2026
 */
public class IntegrationDbTestContextCustomizerFactory implements ContextCustomizerFactory {

    @Override
    public ContextCustomizer createContextCustomizer(Class<?> testClass,
                                                     List<ContextConfigurationAttributes> configAttributes) {
        if (!Boolean.getBoolean(MariaDbLauncherSessionListener.MARKER_PROPERTY)) {
            return null;
        }
        return new FlywayCleanMigrateCustomizer();
    }

    /**
     * Value-based record: instances compare by type, so every test class shares one
     * cacheable {@link ContextCustomizer} and the Spring context cache is not
     * fragmented by per-class instances.
     */
    private record FlywayCleanMigrateCustomizer() implements ContextCustomizer {

        @Override
        public void customizeContext(ConfigurableApplicationContext context, MergedContextConfiguration mergedConfig) {
            // FlywayMigrationStrategy replaces the default migrate-only strategy of the
            // Flyway auto-configuration: clean first so each context starts from a pristine
            // schema (the same semantics as create-drop in the default H2 runs).
            if (context.getBeanFactory() instanceof BeanDefinitionRegistry registry) {
                registry.registerBeanDefinition(
                    "integrationDbFlywayCleanMigrate",
                    BeanDefinitionBuilder
                        .genericBeanDefinition(FlywayMigrationStrategy.class, () -> flyway -> {
                            flyway.clean();
                            flyway.migrate();
                        })
                        .getBeanDefinition());
            } else {
                throw new IllegalStateException(
                    "Bean factory does not support bean definition registration: " + context.getBeanFactory());
            }
        }
    }
}
