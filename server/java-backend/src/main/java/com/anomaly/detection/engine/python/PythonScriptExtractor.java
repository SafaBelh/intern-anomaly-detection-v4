package com.anomaly.detection.engine.python;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;

@Component
public class PythonScriptExtractor {

    private static final Logger log = LoggerFactory.getLogger(PythonScriptExtractor.class);

    @Value("${python.scripts.extract-dir}")
    private String extractDir;

    @PostConstruct
    public void extractScripts() throws IOException {
        Path dir = Paths.get(extractDir);
        Files.createDirectories(dir);

        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        Resource[] scripts = resolver.getResources("classpath:scripts/*.py");

        for (Resource script : scripts) {
            String filename = script.getFilename();
            if (filename == null) continue;

            Path target = dir.resolve(filename);
            try (InputStream in = script.getInputStream()) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
                log.info("Extracted Python script: {} → {}", filename, target);
            }
        }

        log.info("Python scripts ready in {}", extractDir);
    }

    public String getScriptPath(String scriptName) {
        return Paths.get(extractDir, scriptName).toString();
    }
}
