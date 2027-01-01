package com.aegis;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * AEGIS: A Blockchain-Powered Anti-Scalping Event Ticketing and Fair Resale Platform.
 * Main entry point for the modular Spring Boot backend.
 */
@SpringBootApplication
@EnableScheduling
public class AegisApplication {

    private static final Logger log = LoggerFactory.getLogger(AegisApplication.class);

    public static void main(String[] args) {
        loadDotenv();
        SpringApplication.run(AegisApplication.class, args);
    }

    /**
     * Reads local .env file (if present) and registers properties into System properties
     * before Spring ApplicationContext initializes, enabling seamless execution from terminal.
     */
    public static void loadDotenv() {
        File[] candidateLocations = new File[]{
                new File(".env"),
                new File("backend/.env"),
                new File("../.env")
        };

        for (File envFile : candidateLocations) {
            if (envFile.exists() && envFile.isFile()) {
                log.info("Loading environment variables from: {}", envFile.getAbsolutePath());
                try (BufferedReader reader = new BufferedReader(new FileReader(envFile, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        line = line.trim();
                        if (line.isEmpty() || line.startsWith("#")) {
                            continue;
                        }
                        int eqIdx = line.indexOf('=');
                        if (eqIdx > 0) {
                            String key = line.substring(0, eqIdx).trim();
                            String value = line.substring(eqIdx + 1).trim();
                            if ((value.startsWith("\"") && value.endsWith("\"")) ||
                                (value.startsWith("'") && value.endsWith("'"))) {
                                value = value.substring(1, value.length() - 1);
                            }
                            if (System.getenv(key) == null && System.getProperty(key) == null) {
                                System.setProperty(key, value);
                            }
                        }
                    }
                } catch (IOException e) {
                    log.warn("Could not read .env file at {}: {}", envFile.getAbsolutePath(), e.getMessage());
                }
                break;
            }
        }
    }
}
