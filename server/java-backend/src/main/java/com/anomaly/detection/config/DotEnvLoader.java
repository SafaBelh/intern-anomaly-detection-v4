package com.anomaly.detection.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Loads a local {@code .env} into JVM system properties before the Spring context
 * starts, so {@code ${...}} placeholders in application.yml resolve during dev runs.
 *
 * <p>Canonical location is {@code server/.env} (see {@code server/.env.example}).
 * {@code server/.env} is tried first so a run from the repo root prefers it over the
 * docker-compose {@code .env} at the root (which uses {@code DB_NAME}, not {@code DB_URL}).
 * The backend normally runs from {@code server/java-backend}, where {@code ../.env}
 * resolves to it. Under Docker, secrets come from the OS environment and no file is loaded.
 */
public final class DotEnvLoader {

    private static final Logger log = LoggerFactory.getLogger(DotEnvLoader.class);

    private static final Path[] CANDIDATES = {
            Paths.get("server/.env"),
            Paths.get(".env"),
            Paths.get("../.env")
    };

    private DotEnvLoader() {
    }

    public static void loadIntoSystemProperties() {
        for (Path path : CANDIDATES) {
            if (!Files.exists(path)) continue;
            try {
                for (String raw : Files.readAllLines(path)) {
                    applyLine(raw.trim());
                }
                return;
            } catch (IOException e) {
                log.warn("Failed to load .env file {}: {}", path, e.getMessage());
            }
        }
        log.warn("No .env file found — environment variables must be provided via the OS environment.");
    }

    private static void applyLine(String line) {
        if (line.isEmpty() || line.startsWith("#")) return;
        int eqIdx = line.indexOf('=');
        if (eqIdx <= 0) return;
        String key = line.substring(0, eqIdx).trim();
        String value = unquote(line.substring(eqIdx + 1).trim());
        System.setProperty(key, value);
    }

    private static String unquote(String value) {
        if (value.length() >= 2
                && ((value.startsWith("\"") && value.endsWith("\""))
                || (value.startsWith("'") && value.endsWith("'")))) {
            return value.substring(1, value.length() - 1);
        }
        return value;
    }
}
