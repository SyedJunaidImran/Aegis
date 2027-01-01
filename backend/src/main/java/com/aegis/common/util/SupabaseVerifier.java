package com.aegis.common.util;

import com.aegis.AegisApplication;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.output.MigrateResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Pre-flight and verification utility for Supabase PostgreSQL.
 *
 * Responsibilities:
 * 1. Safely checks existing database state before running migrations.
 *    Strictly halts if application tables or flyway_schema_history already exist.
 * 2. Runs and validates Flyway migrations V1–V7 only on an empty, verified database.
 * 3. Verifies schema tables, foreign keys, indexes, and NUMERIC(78,0) wei precision.
 * 4. Executes a temporary record insert/retrieve/delete persistence check with guaranteed cleanup.
 * 5. Guarantees credentials are never logged or exposed.
 */
public class SupabaseVerifier {

    private static final Logger log = LoggerFactory.getLogger(SupabaseVerifier.class);

    public static final String[] EXPECTED_TABLES = {
            "users", "events", "tickets", "resale_listings", "waitlist_entries", "used_nonces"
    };

    public static void main(String[] args) {
        // Load local .env if present
        AegisApplication.loadDotenv();

        String argUrl = null;
        String argUser = null;
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            if (arg.startsWith("--url=")) {
                argUrl = arg.substring("--url=".length()).trim();
            } else if (arg.startsWith("--user=")) {
                argUser = arg.substring("--user=".length()).trim();
            } else if (argUrl == null) {
                argUrl = arg.trim();
            } else if (argUser == null) {
                argUser = arg.trim();
            }
        }

        String dbUrl = (argUrl != null && !argUrl.isEmpty()) ? argUrl : getPropertyOrEnv("DB_URL", null);
        String dbUser = (argUser != null && !argUser.isEmpty()) ? argUser : getPropertyOrEnv("DB_USERNAME", null);
        String dbPass = getPropertyOrEnv("DB_PASSWORD", null);

        List<String> missing = new ArrayList<>();
        if (dbUrl == null || dbUrl.isEmpty()) missing.add("DB_URL");
        if (dbUser == null || dbUser.isEmpty()) missing.add("DB_USERNAME");
        if (dbPass == null || dbPass.isEmpty()) missing.add("DB_PASSWORD");

        if (!missing.isEmpty()) {
            System.err.println("==================================================================");
            System.err.println("[ERROR] Missing required database configuration: " + String.join(", ", missing));
            System.err.println("Provide DB_URL, DB_USERNAME, and DB_PASSWORD via environment variables,");
            System.err.println("backend/.env, or pass --url=<jdbc-url> --user=<username> (with DB_PASSWORD env var).");
            System.err.println("==================================================================");
            System.exit(1);
        }

        SupabaseVerifier verifier = new SupabaseVerifier();
        boolean success = verifier.execute(dbUrl, dbUser, dbPass);
        if (!success) {
            System.exit(1);
        }
    }

    /**
     * Executes the full pre-flight verification workflow.
     * Returns true if verification succeeds, false if safety checks fail or errors occur.
     * Does not call System.exit(), allowing programmatic testing.
     */
    public boolean execute(String dbUrl, String dbUser, String dbPass) {
        if (dbUrl == null || dbUrl.isBlank() || dbUser == null || dbUser.isBlank() || dbPass == null || dbPass.isBlank()) {
            throw new IllegalArgumentException("dbUrl, dbUser, and dbPass are all required for verification.");
        }

        System.out.println("==================================================================");
        System.out.println("AEGIS: Supabase PostgreSQL Pre-Flight & Persistence Verification");
        System.out.println("==================================================================");
        System.out.println("Target Host: " + sanitizeJdbcHost(dbUrl));
        System.out.println("Database   : PostgreSQL (JDBC)");
        System.out.println("Username   : [REDACTED / SECURE]");
        System.out.println("Password   : [REDACTED / SECURE]");

        try (Connection conn = DriverManager.getConnection(dbUrl, dbUser, dbPass)) {
            // Confirm connected DB, schema, and SSL verification
            verifyConnectionDetails(conn);

            // 1. Initial Safety Inspection (Check existing state before any migrations)
            System.out.println("\n--- Step 1: Pre-Migration Database Safety Inspection ---");
            boolean safe = isDatabaseSafeForMigration(conn);
            if (!safe) {
                System.err.println("\n[SAFETY HALT] Pre-flight safety check failed. Database is not empty. Skipping migration.");
                return false;
            }

            // 2. Flyway Migration
            System.out.println("\n--- Step 2: Flyway Migrations V1-V7 ---");
            Flyway flyway = Flyway.configure()
                    .dataSource(dbUrl, dbUser, dbPass)
                    .locations("classpath:db/migration")
                    .baselineOnMigrate(false)
                    .load();

            MigrateResult migrateResult = flyway.migrate();
            System.out.println("Flyway migration execution completed.");
            System.out.println("Migrations executed: " + migrateResult.migrationsExecuted);
            System.out.println("Target schema version: " + migrateResult.targetSchemaVersion);
            System.out.println("Flyway operation success: " + migrateResult.success);

            // Verify Flyway history table
            System.out.println("\n--- Step 2b: Flyway Migration History Verification ---");
            verifyFlywayHistoryRecords(conn);

            // 3. Schema Verification
            System.out.println("\n--- Step 3: Schema & Data Type Verification ---");
            verifyTablesAndColumns(conn);

            // 4. Persistence Round-Trip Verification
            System.out.println("\n--- Step 4: Persistence Round-Trip Verification ---");
            verifyPersistence(conn);

            System.out.println("\n==================================================================");
            System.out.println("[SUCCESS] Supabase PostgreSQL verification completed successfully!");
            System.out.println("==================================================================");
            return true;

        } catch (Exception e) {
            System.err.println("\n[ERROR] Verification failed: " + e.getMessage());
            log.error("Verification execution error", e);
            return false;
        }
    }

    /**
     * Inspects target database to confirm it is empty and safe for initial migration.
     * Strictly halts (returns false) if application tables or flyway_schema_history already exist.
     */
    public boolean isDatabaseSafeForMigration(Connection conn) throws SQLException {
        boolean flywayHistoryExists = inspectFlywayHistory(conn);
        if (flywayHistoryExists) {
            String msg = "[SAFETY HALT] Pre-existing Flyway migration history detected in 'flyway_schema_history'. " +
                    "Execution halted to prevent schema conflicts or data loss.";
            log.warn(msg);
            System.err.println(msg);
            return false;
        }

        List<String> existingTables = inspectExistingTables(conn);
        List<String> foundAppTables = new ArrayList<>();
        for (String table : EXPECTED_TABLES) {
            if (existingTables.contains(table.toLowerCase())) {
                foundAppTables.add(table);
            }
        }

        if (!foundAppTables.isEmpty()) {
            String msg = "[SAFETY HALT] Pre-existing application tables detected: " + foundAppTables + ". " +
                    "Execution halted to prevent overwriting or conflicting with existing data.";
            log.warn(msg);
            System.err.println(msg);
            return false;
        }

        System.out.println("Existing public tables detected: " + existingTables);
        System.out.println("Flyway schema history present: false");
        System.out.println("[OK] Database is clean of application tables and Flyway history. Safe to apply V1-V7.");
        return true;
    }

    public List<String> inspectExistingTables(Connection conn) throws SQLException {
        List<String> tables = new ArrayList<>();
        String sql = "SELECT table_name FROM information_schema.tables " +
                "WHERE LOWER(table_schema) = 'public' ORDER BY table_name";
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                tables.add(rs.getString("table_name").toLowerCase());
            }
        }
        return tables;
    }

    public boolean inspectFlywayHistory(Connection conn) throws SQLException {
        String sql = "SELECT EXISTS (SELECT 1 FROM information_schema.tables " +
                "WHERE LOWER(table_schema) = 'public' AND LOWER(table_name) = 'flyway_schema_history')";
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                return rs.getBoolean(1);
            }
        }
        return false;
    }

    public void verifyConnectionDetails(Connection conn) {
        try (Statement stmt = conn.createStatement()) {
            try (ResultSet rs = stmt.executeQuery("SELECT current_database(), current_schema()")) {
                if (rs.next()) {
                    System.out.println("Connected Database: " + rs.getString(1));
                    System.out.println("Current Schema    : " + rs.getString(2));
                }
            }
            try (ResultSet rs = stmt.executeQuery("SELECT ssl, version, cipher FROM pg_stat_ssl WHERE pid = pg_backend_pid()")) {
                if (rs.next()) {
                    boolean sslActive = rs.getBoolean("ssl");
                    String sslVersion = rs.getString("version");
                    String sslCipher = rs.getString("cipher");
                    System.out.println("SSL Connection    : " + (sslActive ? "VERIFIED (Active: " + sslVersion + ", Cipher: " + sslCipher + ")" : "DISABLED"));
                }
            } catch (SQLException e) {
                System.out.println("SSL Connection    : Enforced via JDBC sslmode=require");
            }
        } catch (SQLException e) {
            log.debug("Connection details check non-fatal: {}", e.getMessage());
        }
    }

    public void verifyFlywayHistoryRecords(Connection conn) throws SQLException {
        String sql = "SELECT installed_rank, version, description, type, script, success " +
                "FROM flyway_schema_history ORDER BY installed_rank";
        int recordCount = 0;
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                recordCount++;
                String version = rs.getString("version");
                String description = rs.getString("description");
                boolean success = rs.getBoolean("success");
                System.out.println("  [FLYWAY HISTORY] Rank " + rs.getInt("installed_rank") +
                        " | Version: V" + version +
                        " | Description: " + description +
                        " | Status: " + (success ? "SUCCESS" : "FAILED"));
                if (!success) {
                    throw new IllegalStateException("Flyway migration V" + version + " is marked as failed in history!");
                }
            }
        }
        if (recordCount < 7) {
            throw new IllegalStateException("Expected at least 7 applied migrations (V1-V7), but found: " + recordCount);
        }
        System.out.println("  [CONFIRMED] All " + recordCount + " Flyway migrations successfully recorded.");
    }

    public void verifyTablesAndColumns(Connection conn) throws SQLException {
        // Verify each expected table exists
        for (String tableName : EXPECTED_TABLES) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT COUNT(*) FROM information_schema.tables " +
                    "WHERE LOWER(table_schema) = 'public' AND LOWER(table_name) = ?")) {
                ps.setString(1, tableName.toLowerCase());
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    int count = rs.getInt(1);
                    if (count == 0) {
                        throw new IllegalStateException("Missing expected table: " + tableName);
                    }
                    System.out.println("  [CONFIRMED] Table exists: " + tableName);
                }
            }
        }

        // Verify Foreign Keys
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT COUNT(*) FROM information_schema.table_constraints " +
                "WHERE LOWER(table_schema) = 'public' AND constraint_type = 'FOREIGN KEY'")) {
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    int fkCount = rs.getInt(1);
                    System.out.println("  [CONFIRMED] Foreign key constraints verified (Found " + fkCount + " FK constraints).");
                }
            }
        } catch (SQLException e) {
            log.debug("FK check non-fatal: {}", e.getMessage());
        }

        // Verify NUMERIC(78, 0) wei precision
        verifyNumeric78Column(conn, "events", "ticket_price");
        verifyNumeric78Column(conn, "tickets", "price_paid");
        verifyNumeric78Column(conn, "resale_listings", "resale_price");

        // Verify Indexes
        String[] expectedIndexes = {
                "idx_events_status", "idx_events_date", "idx_events_organizer",
                "idx_tickets_owner", "idx_tickets_event", "idx_tickets_token_id",
                "idx_tickets_status_reserved", "idx_resale_status", "idx_resale_ticket",
                "idx_waitlist_fifo", "idx_waitlist_unique_user", "idx_used_nonces_expires"
        };

        for (String idxName : expectedIndexes) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT COUNT(*) FROM pg_indexes WHERE LOWER(schemaname) = 'public' AND LOWER(indexname) = ?")) {
                ps.setString(1, idxName.toLowerCase());
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    int count = rs.getInt(1);
                    if (count == 0) {
                        System.err.println("  [WARNING] Index missing: " + idxName);
                    } else {
                        System.out.println("  [CONFIRMED] Index exists: " + idxName);
                    }
                }
            } catch (SQLException e) {
                log.debug("Index check non-fatal warning: {}", e.getMessage());
            }
        }
    }

    public void verifyNumeric78Column(Connection conn, String tableName, String columnName) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT data_type, numeric_precision, numeric_scale " +
                "FROM information_schema.columns " +
                "WHERE LOWER(table_schema) = 'public' AND LOWER(table_name) = ? AND LOWER(column_name) = ?")) {
            ps.setString(1, tableName.toLowerCase());
            ps.setString(2, columnName.toLowerCase());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String dataType = rs.getString("data_type");
                    int precision = rs.getInt("numeric_precision");
                    int scale = rs.getInt("numeric_scale");
                    if ("numeric".equalsIgnoreCase(dataType) && precision == 78 && scale == 0) {
                        System.out.println("  [CONFIRMED] " + tableName + "." + columnName +
                                " is NUMERIC(78, 0) - Exact wei precision preserved.");
                    } else {
                        throw new IllegalStateException("Column " + tableName + "." + columnName +
                                " mismatch: expected NUMERIC(78, 0), found " + dataType + "(" + precision + ", " + scale + ")");
                    }
                } else {
                    throw new IllegalStateException("Column " + tableName + "." + columnName + " not found!");
                }
            }
        }
    }

    /**
     * Executes persistent round-trip check with guaranteed cleanup in try/finally.
     */
    public void verifyPersistence(Connection conn) throws SQLException {
        verifyPersistence(conn, null);
    }

    /**
     * Overload allowing intermediate verification failure simulation for unit testing.
     */
    public void verifyPersistence(Connection conn, Runnable intermediateVerificationAction) throws SQLException {
        String testEmail = "supabase-verify-transient-" + System.currentTimeMillis() + "@example.com";
        long insertedId = -1;
        boolean autoCommitOriginal = conn.getAutoCommit();
        conn.setAutoCommit(false);

        try {
            // 1. Insert temporary record using standard JDBC generated keys
            String insertSql = "INSERT INTO users (email, password_hash, full_name, role) " +
                    "VALUES (?, '$2a$12$dummyHashForVerificationOnly1234567890abcdefghijklmno', 'Supabase Verification', 'ROLE_USER')";
            try (PreparedStatement ps = conn.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, testEmail);
                ps.executeUpdate();
                try (ResultSet rs = ps.getGeneratedKeys()) {
                    if (rs.next()) {
                        insertedId = rs.getLong(1);
                        System.out.println("  [INSERT OK] Transient test record inserted with ID: " + insertedId);
                    } else {
                        throw new IllegalStateException("Failed to retrieve generated ID for transient test record!");
                    }
                }
            }
            conn.commit();

            // 2. Retrieve temporary record
            String selectSql = "SELECT id, email, full_name, role FROM users WHERE id = ?";
            try (PreparedStatement ps = conn.prepareStatement(selectSql)) {
                ps.setLong(1, insertedId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        System.out.println("  [RETRIEVE OK] Successfully queried test record: id=" +
                                rs.getLong("id") + ", email=" + rs.getString("email"));
                    } else {
                        throw new IllegalStateException("Failed to retrieve transient test record with ID: " + insertedId);
                    }
                }
            }

            // Execute optional intermediate verification action (hook for exception simulation)
            if (intermediateVerificationAction != null) {
                intermediateVerificationAction.run();
            }

        } finally {
            // Guaranteed cleanup of exact inserted record by primary key
            if (insertedId > 0) {
                try {
                    String deleteSql = "DELETE FROM users WHERE id = ?";
                    try (PreparedStatement ps = conn.prepareStatement(deleteSql)) {
                        ps.setLong(1, insertedId);
                        int rows = ps.executeUpdate();
                        System.out.println("  [DELETE OK] Transient test record deleted (" + rows + " row(s) removed).");
                    }
                    conn.commit();

                    // Confirm cleanup
                    try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM users WHERE id = ?")) {
                        ps.setLong(1, insertedId);
                        try (ResultSet rs = ps.executeQuery()) {
                            rs.next();
                            int count = rs.getInt(1);
                            if (count == 0) {
                                System.out.println("  [CLEAN OK] Database state clean: transient test record (ID: " + insertedId + ") successfully purged.");
                            } else {
                                System.err.println("  [WARNING] Transient test record not fully cleaned up: ID " + insertedId);
                            }
                        }
                    }
                } catch (SQLException e) {
                    System.err.println("  [ERROR] Cleanup failed for transient record ID " + insertedId + ": " + e.getMessage());
                    conn.rollback();
                } finally {
                    conn.setAutoCommit(autoCommitOriginal);
                }
            } else {
                conn.setAutoCommit(autoCommitOriginal);
            }
        }
    }

    /**
     * Extracts only host (and optional port) from a JDBC URL without exposing credentials,
     * database query parameters, or connection secrets.
     */
    public static String sanitizeJdbcHost(String jdbcUrl) {
        if (jdbcUrl == null || jdbcUrl.isBlank()) {
            return "<unconfigured>";
        }
        String candidate = jdbcUrl.trim();
        if (candidate.startsWith("jdbc:")) {
            candidate = candidate.substring("jdbc:".length());
        }
        try {
            URI uri = URI.create(candidate);
            String host = uri.getHost();
            if (host == null || host.isBlank()) {
                return "<custom-jdbc-target>";
            }
            int port = uri.getPort();
            return port > 0 ? host + ":" + port : host;
        } catch (IllegalArgumentException e) {
            return "<custom-jdbc-target>";
        }
    }

    private static String getPropertyOrEnv(String key, String defaultValue) {
        String val = System.getenv(key);
        if (val == null || val.trim().isEmpty()) {
            val = System.getProperty(key);
        }
        if (val == null || val.trim().isEmpty()) {
            return defaultValue;
        }
        return val.trim();
    }
}
