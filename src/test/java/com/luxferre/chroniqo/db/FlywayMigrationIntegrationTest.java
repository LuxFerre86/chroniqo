package com.luxferre.chroniqo.db;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * DEV-2: verifies the complete Flyway migration set (V1–V14) against the real MariaDB
 * engine of the integration-db mode. Runs only under the Maven profile
 * {@code -Pintegration-db} — the default H2 test setup never executes the migrations
 * (its schema is Hibernate-generated), so these checks would be meaningless there.
 *
 * <p>Covered: all migrations applied successfully in order, the Flyway history
 * validates, the resulting schema contains the columns and tables added by later
 * migrations, and the {@code absences} ENUM extension from V6 is effective.</p>
 *
 * @author Luxferre86
 * @since 24.12.2026
 */
@SpringBootTest
@EnabledIfSystemProperty(named = "app.integration-db", matches = "true")
class FlywayMigrationIntegrationTest {

    @Autowired
    private Flyway flyway;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void allMigrationsAppliedInOrder() {
        var versions = jdbcTemplate.queryForList(
            "SELECT `version` FROM `flyway_schema_history` WHERE `success` = 1 ORDER BY `installed_rank`",
            String.class);
        assertThat(versions).containsExactly("1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12", "13", "14");
    }

    @Test
    void migrationHistoryValidates() {
        assertThatCode(flyway::validate).doesNotThrowAnyException();
    }

    @Test
    void schemaContainsColumnsAddedByLaterMigrations() {
        assertColumn("users", "language");            // V10: user interface language
        assertColumn("users", "reset_token_hash");    // V11: hashed auth tokens
        assertColumn("users", "totp_enabled");        // V13: TOTP two-factor
        assertColumn("users", "totp_secret_cipher");  // V13: TOTP two-factor
        assertColumn("users", "totp_last_used_step"); // V13: TOTP two-factor
        assertColumn("reminder_settings", "week_summary_enabled");   // V14: weekly summary push
        assertColumn("reminder_settings", "week_summary_time");      // V14: weekly summary push
        assertColumn("reminder_settings", "last_week_summary_date"); // V14: weekly summary push
    }

    @Test
    void absencesTypeEnumContainsValuesFromV6() {
        var columnType = jdbcTemplate.queryForObject(
            "SELECT `COLUMN_TYPE` FROM information_schema.`COLUMNS` "
                + "WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'absences' AND `COLUMN_NAME` = 'type'",
            String.class);
        assertThat(columnType)
            .contains("VACATION", "SICK", "FLEX_DAY", "PARENTAL_LEAVE", "BUSINESS_TRIP", "SPECIAL_LEAVE");
    }

    @Test
    void tablesCreatedByLaterMigrationsExist() {
        assertTable("vacation_entitlements"); // V7
        assertTable("custom_holidays");       // V8
        assertTable("remember_me_tokens");    // V12
        assertTable("recovery_codes");        // V13
    }

    private void assertColumn(String table, String column) {
        var count = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM information_schema.`COLUMNS` "
                + "WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = ? AND `COLUMN_NAME` = ?",
            Integer.class, table, column);
        assertThat(count).as("column %s.%s", table, column).isEqualTo(1);
    }

    private void assertTable(String table) {
        var count = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM information_schema.`TABLES` "
                + "WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = ?",
            Integer.class, table);
        assertThat(count).as("table %s", table).isEqualTo(1);
    }
}
