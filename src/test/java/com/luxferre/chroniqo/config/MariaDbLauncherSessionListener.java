package com.luxferre.chroniqo.config;

import org.junit.platform.launcher.LauncherSession;
import org.junit.platform.launcher.LauncherSessionListener;

/**
 * Starts one shared MariaDB Testcontainers instance for the whole test JVM when the
 * integration-db mode is active (Maven profile {@code -Pintegration-db}, which sets the
 * {@code app.integration-db} system property) and exposes its JDBC connection details
 * as system properties, so every {@code @SpringBootTest} context uses the container
 * instead of the H2 defaults from {@code application.properties}.
 *
 * <p>Without the marker property the listener is a no-op, which keeps the default H2
 * runs (PR builds, local {@code mvn verify}) unchanged. It is registered via
 * {@code META-INF/services/org.junit.platform.launcher.LauncherSessionListener}, so no
 * test class needs to reference it. The container handling lives in
 * {@link MariaDbTestContainer}, a class that is only loaded in integration-db mode
 * because the Testcontainers dependencies exist only there.</p>
 *
 * @author Luxferre86
 * @since 24.12.2026
 */
public class MariaDbLauncherSessionListener implements LauncherSessionListener {

    /** Marker system property, set by the surefire configuration of the integration-db profile. */
    static final String MARKER_PROPERTY = "app.integration-db";

    @Override
    public void launcherSessionOpened(LauncherSession session) {
        if (Boolean.getBoolean(MARKER_PROPERTY)) {
            MariaDbTestContainer.start();
        }
    }

    @Override
    public void launcherSessionClosed(LauncherSession session) {
        if (Boolean.getBoolean(MARKER_PROPERTY)) {
            MariaDbTestContainer.stop();
        }
    }
}
