package com.aegis.common.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Focused safety tests for SupabaseVerifier.
 * Validates pre-migration halting guards and guaranteed cleanup under failure conditions.
 */
class SupabaseVerifierTest {

    private final SupabaseVerifier verifier = new SupabaseVerifier();

    private Connection createIsolatedH2Connection() throws Exception {
        String dbName = "verifier_test_" + UUID.randomUUID().toString().replace("-", "");
        String url = "jdbc:h2:mem:" + dbName + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1";
        return DriverManager.getConnection(url, "sa", "");
    }

    @Test
    @DisplayName("Fix 1: Should halt and skip migration if application table already exists")
    void shouldHaltWhenApplicationTableAlreadyExists() throws Exception {
        try (Connection conn = createIsolatedH2Connection();
             Statement stmt = conn.createStatement()) {

            // Simulate pre-existing application table in target database
            stmt.execute("CREATE TABLE users (id BIGSERIAL PRIMARY KEY, email VARCHAR(255));");

            boolean isSafe = verifier.isDatabaseSafeForMigration(conn);

            assertFalse(isSafe, "Pre-flight check must return false when application tables pre-exist");
        }
    }

    @Test
    @DisplayName("Fix 1: Should halt and skip migration if flyway_schema_history already exists")
    void shouldHaltWhenFlywayHistoryAlreadyExists() throws Exception {
        try (Connection conn = createIsolatedH2Connection();
             Statement stmt = conn.createStatement()) {

            // Simulate pre-existing Flyway migration history table
            stmt.execute("CREATE TABLE flyway_schema_history (installed_rank INT PRIMARY KEY, version VARCHAR(50));");

            boolean isSafe = verifier.isDatabaseSafeForMigration(conn);

            assertFalse(isSafe, "Pre-flight check must return false when flyway_schema_history pre-exists");
        }
    }

    @Test
    @DisplayName("Fix 1: Should confirm database is safe when empty of application tables and Flyway history")
    void shouldConfirmDatabaseSafeWhenEmpty() throws Exception {
        try (Connection conn = createIsolatedH2Connection()) {
            boolean isSafe = verifier.isDatabaseSafeForMigration(conn);

            assertTrue(isSafe, "Pre-flight check must return true when database is clean and empty");
        }
    }

    @Test
    @DisplayName("Fix 2: Should guarantee temporary record cleanup even when an exception is thrown")
    void shouldGuaranteeTemporaryRecordCleanupEvenWhenExceptionThrown() throws Exception {
        try (Connection conn = createIsolatedH2Connection();
             Statement stmt = conn.createStatement()) {

            // Create schema for users table
            stmt.execute("CREATE TABLE users (" +
                    "id BIGSERIAL PRIMARY KEY, " +
                    "email VARCHAR(255) NOT NULL UNIQUE, " +
                    "password_hash VARCHAR(255) NOT NULL, " +
                    "full_name VARCHAR(255) NOT NULL, " +
                    "role VARCHAR(20) NOT NULL DEFAULT 'ROLE_USER'" +
                    ");");

            // Seed pre-existing legitimate user data that must NOT be touched
            stmt.execute("INSERT INTO users (email, password_hash, full_name, role) " +
                    "VALUES ('real_customer@example.com', 'bcrypt_hash', 'Real Customer', 'ROLE_USER');");

            // Execute verifyPersistence with an injected exception during verification phase
            RuntimeException thrown = assertThrows(RuntimeException.class, () -> {
                verifier.verifyPersistence(conn, () -> {
                    throw new RuntimeException("Simulated unexpected failure during persistence verification");
                });
            });

            assertEquals("Simulated unexpected failure during persistence verification", thrown.getMessage());

            // Verify Fix 2: Pre-existing user data must remain untouched
            try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM users WHERE email = 'real_customer@example.com'");
                 ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertEquals(1, rs.getInt(1), "Pre-existing user data must be completely preserved");
            }

            // Verify Fix 2: Transient test record must be completely deleted despite the exception
            try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM users WHERE email LIKE 'supabase-verify-transient-%'");
                 ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertEquals(0, rs.getInt(1), "Transient test record must be guaranteed cleaned up via finally block");
            }
        }
    }

    @Test
    @DisplayName("Fix 2: Should successfully complete persistence round-trip when no exception occurs")
    void shouldSuccessfullyCompletePersistenceRoundTripWhenNormal() throws Exception {
        try (Connection conn = createIsolatedH2Connection();
             Statement stmt = conn.createStatement()) {

            stmt.execute("CREATE TABLE users (" +
                    "id BIGSERIAL PRIMARY KEY, " +
                    "email VARCHAR(255) NOT NULL UNIQUE, " +
                    "password_hash VARCHAR(255) NOT NULL, " +
                    "full_name VARCHAR(255) NOT NULL, " +
                    "role VARCHAR(20) NOT NULL DEFAULT 'ROLE_USER'" +
                    ");");

            // Normal verification round-trip
            assertDoesNotThrow(() -> verifier.verifyPersistence(conn));

            // Confirm 0 residual test records in users
            try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM users WHERE email LIKE 'supabase-verify-transient-%'");
                 ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertEquals(0, rs.getInt(1), "All transient verification rows must be cleanly removed");
            }
        }
    }

    @Test
    @DisplayName("Security: Should sanitize JDBC host without leaking credentials or query parameters")
    void shouldSanitizeJdbcHost() {
        String url = "jdbc:postgresql://user:superSecret@db.example.com:5432/postgres?sslmode=require&password=leak";
        String sanitized = SupabaseVerifier.sanitizeJdbcHost(url);

        assertEquals("db.example.com:5432", sanitized);
        assertFalse(sanitized.contains("superSecret"));
        assertFalse(sanitized.contains("leak"));
        assertEquals("<unconfigured>", SupabaseVerifier.sanitizeJdbcHost("  "));
        assertEquals("<custom-jdbc-target>", SupabaseVerifier.sanitizeJdbcHost("jdbc:h2:mem:testdb"));
    }

    @Test
    @DisplayName("Security: Should reject missing database configuration in execute()")
    void shouldRejectMissingConfig() {
        assertThrows(IllegalArgumentException.class, () -> verifier.execute("", "user", "pass"));
        assertThrows(IllegalArgumentException.class, () -> verifier.execute("jdbc:postgresql://host/db", "", "pass"));
        assertThrows(IllegalArgumentException.class, () -> verifier.execute("jdbc:postgresql://host/db", "user", "  "));
    }
}

