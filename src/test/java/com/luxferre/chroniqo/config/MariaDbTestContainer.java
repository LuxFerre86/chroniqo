package com.luxferre.chroniqo.config;

import lombok.extern.slf4j.Slf4j;
import org.testcontainers.mariadb.MariaDBContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Singleton wrapper around the MariaDB Testcontainers instance of the integration-db
 * mode (Maven profile {@code -Pintegration-db}). Uses the same image and database
 * name as docker-compose and production so the suite exercises the real engine.
 *
 * <p>{@link #start()} exposes the JDBC connection details as Spring system properties,
 * which take precedence over the H2 defaults in {@code application.properties}; the
 * profile-specific {@code application-integrationdb.properties} enables Flyway on
 * top. {@link #stop()} releases the instance when the test JVM ends.</p>
 *
 * <p>This class references the Testcontainers classes and therefore must only be
 * loaded when the integration-db dependencies are on the classpath (see
 * {@link MariaDbLauncherSessionListener}).</p>
 *
 * @author Luxferre86
 * @since 24.12.2026
 */
@Slf4j
final class MariaDbTestContainer {

    /** Same image and database name as docker-compose and production. */
    static final String IMAGE = "mariadb:13.1";
    static final String DATABASE_NAME = "chroniqo";

    private static MariaDBContainer container;

    private MariaDbTestContainer() {
    }

    static void start() {
        log.info("Starting MariaDB test container ({}) for the integration-db test run", IMAGE);
        container = new MariaDBContainer(DockerImageName.parse(IMAGE)).withDatabaseName(DATABASE_NAME);
        container.start();
        System.setProperty("spring.datasource.url", container.getJdbcUrl());
        System.setProperty("spring.datasource.username", container.getUsername());
        System.setProperty("spring.datasource.password", container.getPassword());
    }

    static void stop() {
        if (container == null) {
            return;
        }
        container.stop();
        container = null;
        System.clearProperty("spring.datasource.url");
        System.clearProperty("spring.datasource.username");
        System.clearProperty("spring.datasource.password");
    }
}
