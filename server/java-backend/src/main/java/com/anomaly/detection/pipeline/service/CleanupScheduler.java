package com.anomaly.detection.pipeline.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.stream.Stream;

@Component
@ConditionalOnProperty(name = "cleanup.enabled", havingValue = "true")
public class CleanupScheduler {

    private static final Logger log = LoggerFactory.getLogger(CleanupScheduler.class);

    @Value("${app.uploads.dir:uploads}")
    private String uploadsDirProperty;

    @Scheduled(cron = "${cleanup.cron:0 0 3 * * ?}")
    public void cleanupOldUploads() {
        Path uploadDir = Paths.get(uploadsDirProperty);
        if (!Files.exists(uploadDir) || !Files.isDirectory(uploadDir)) {
            return;
        }

        Instant threshold = Instant.now().minus(7, ChronoUnit.DAYS);

        try (Stream<Path> files = Files.list(uploadDir)) {
            files.filter(Files::isRegularFile).forEach(file -> {
                try {
                    Instant lastModified = Files.getLastModifiedTime(file).toInstant();
                    if (lastModified.isBefore(threshold)) {
                        Files.delete(file);
                        log.info("Deleted old upload file: {}", file.getFileName());
                    }
                } catch (Exception e) {
                    log.error("Failed to delete file {}: {}", file.getFileName(), e.getMessage());
                }
            });
        } catch (Exception e) {
            log.error("Failed to list files in uploads directory: {}", e.getMessage(), e);
        }
    }
}
