package com.anomaly.detection.engine.python;

import com.anomaly.detection.common.exception.PythonEngineException;
import tools.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

@Component
public class PythonScriptRunner {

    private static final Logger log = LoggerFactory.getLogger(PythonScriptRunner.class);

    private final PythonScriptExtractor extractor;
    private final ObjectMapper objectMapper;

    @Value("${python.scripts.executable}")
    private String pythonExecutable;

    @Value("${python.scripts.timeout-seconds}")
    private int timeoutSeconds;

    @Value("${python.engine.required:true}")
    private boolean engineRequired;

    public PythonScriptRunner(PythonScriptExtractor extractor, ObjectMapper objectMapper) {
        this.extractor = extractor;
        this.objectMapper = objectMapper;
    }

    public boolean isEngineRequired() {
        return engineRequired;
    }

    public String getResolvedExecutableOrNull() {
        try {
            return resolvePythonExecutable();
        } catch (Exception _) {
            return null;
        }
    }

    public String getUnavailableReason() {
        try {
            resolvePythonExecutable();
            return null;
        } catch (Exception e) {
            return e.getMessage();
        }
    }

    public void assertEngineAvailable() {
        if (!engineRequired) return;
        resolvePythonExecutable();
    }

    public SeriesComputeResponse computeSeries(SeriesComputeRequest request) {
        try {
            String json = objectMapper.writeValueAsString(request);
            String output = runScript("compute_series.py", json);
            return objectMapper.readValue(output, SeriesComputeResponse.class);
        } catch (PythonEngineException e) {

            throw e;
        } catch (Exception e) {
            log.error("compute_series.py FAILED. Cause: {}", e.getMessage(), e);
            if (engineRequired) {
                throw new PythonEngineException(
                        "Échec du moteur Python (compute_series.py) : " + e.getMessage(), false, e);
            }
            log.warn("python.engine.required=false — returning empty series (dev fallback)");
            SeriesComputeResponse fallback = new SeriesComputeResponse();
            fallback.setSeries(java.util.Collections.emptyList());
            return fallback;
        }
    }

    public DetectResponse detect(DetectRequest request) {
        try {
            String json = objectMapper.writeValueAsString(java.util.List.of(request));
            String output = runScript("detect.py", json);

            java.util.List<DetectResponse> results = objectMapper.readValue(output,
                    new tools.jackson.core.type.TypeReference<>() {});

            return results.isEmpty() ? DetectResponse.fallback() : results.get(0);
        } catch (PythonEngineException e) {
            throw e;
        } catch (Exception e) {
            log.error("detect.py FAILED. Cause: {}", e.getMessage(), e);
            if (engineRequired) {
                throw new PythonEngineException(
                        "Échec du moteur Python (detect.py) : " + e.getMessage(), false, e);
            }
            log.warn("python.engine.required=false — applying score=0 (dev fallback)");
            return DetectResponse.fallback();
        }
    }

    public java.util.List<DetectResponse> detectBatch(java.util.List<DetectRequest> requests) {
        if (requests.isEmpty()) return java.util.Collections.emptyList();
        try {
            String json = objectMapper.writeValueAsString(requests);
            String output = runScript("detect.py", json);
            return objectMapper.readValue(output, new tools.jackson.core.type.TypeReference<java.util.List<DetectResponse>>() {});
        } catch (PythonEngineException e) {
            throw e;
        } catch (Exception e) {
            log.error("detect.py batch FAILED. Cause: {}", e.getMessage(), e);
            if (engineRequired) {
                throw new PythonEngineException(
                        "Échec du moteur Python (detect.py, lot) : " + e.getMessage(), false, e);
            }
            log.warn("python.engine.required=false — applying score=0 for all (dev fallback)");
            return requests.stream().map(r -> DetectResponse.fallback()).toList();
        }
    }

    private volatile String resolvedPython;

    private void validateExecutableChars(String executable) {
        if (executable.contains(";") || executable.contains("|") ||
            executable.contains("&") || executable.contains("$") ||
            executable.contains("`") || executable.contains(">") ||
            executable.contains("<") || executable.contains("(") ||
            executable.contains(")") || executable.contains("\n")) {
            throw new IllegalArgumentException("Python executable path contains invalid characters: " + executable);
        }
    }

    private String resolvePythonExecutable() {
        String cached = resolvedPython;
        if (cached != null) return cached;

        java.util.List<String> candidates = new java.util.ArrayList<>();
        if (pythonExecutable != null && !pythonExecutable.isBlank()) candidates.add(pythonExecutable);
        for (String fallback : java.util.List.of("python", "py", "python3")) {
            if (!candidates.contains(fallback)) candidates.add(fallback);
        }
        for (String candidate : candidates) {
            validateExecutableChars(candidate);
            String found = findExecutable(candidate);
            if (found != null) {
                if (!candidate.equals(pythonExecutable)) {
                    log.info("Python executable '{}' not found — using '{}' instead", pythonExecutable, found);
                }
                log.info("Python analysis engine resolved: {}", found);
                resolvedPython = found;
                return found;
            }
        }

        String wellKnown = probeWellKnownWindowsPython();
        if (wellKnown != null) {
            log.info("Python analysis engine resolved via well-known location: {}", wellKnown);
            resolvedPython = wellKnown;
            return wellKnown;
        }

        throw new PythonEngineException(
                PythonEngineException.UNAVAILABLE_MESSAGE
                        + " (aucun exécutable Python réel trouvé — le PATH n'expose que les alias Microsoft Store."
                        + " Désactivez-les dans Paramètres > Applications > Alias d'exécution, ou définissez"
                        + " python.scripts.executable / la variable PYTHON_EXECUTABLE sur le chemin de python.exe.)",
                true);
    }

    private String probeWellKnownWindowsPython() {
        boolean windows = System.getProperty("os.name", "").toLowerCase().contains("win");
        if (!windows) return null;
        String localAppData = System.getenv("LOCALAPPDATA");
        for (java.nio.file.Path root : wellKnownPythonRoots(localAppData)) {
            String executable = pythonExecutableInRoot(root);
            if (executable != null) return executable;
        }
        return pythonLauncher(localAppData);
    }

    private String findExecutable(String command) {
        if (command.contains("/") || command.contains("\\")) {
            return executablePath(command);
        }
        String pathEnv = System.getenv("PATH");
        if (pathEnv == null) return null;
        boolean windows = System.getProperty("os.name", "").toLowerCase().contains("win");
        String[] extensions = windows ? new String[]{".exe", ".cmd", ".bat", ""} : new String[]{""};
        for (String dir : pathEnv.split(java.io.File.pathSeparator)) {
            if (skipPathDir(dir)) continue;
            String found = findInPathDir(dir, command, extensions);
            if (found != null) return found;
        }
        return null;
    }

    private java.util.List<java.nio.file.Path> wellKnownPythonRoots(String localAppData) {
        java.util.List<java.nio.file.Path> roots = new java.util.ArrayList<>();
        if (localAppData != null && !localAppData.isBlank()) {
            roots.add(Paths.get(localAppData, "Programs", "Python"));
        }
        String programFiles = System.getenv("ProgramFiles");
        if (programFiles != null && !programFiles.isBlank()) roots.add(Paths.get(programFiles));
        return roots;
    }

    private String pythonExecutableInRoot(java.nio.file.Path root) {
        if (!Files.isDirectory(root)) return null;
        try (java.util.stream.Stream<java.nio.file.Path> dirs = Files.list(root)) {
            return dirs
                    .filter(Files::isDirectory)
                    .filter(p -> p.getFileName().toString().toLowerCase().startsWith("python"))
                    .map(p -> p.resolve("python.exe"))
                    .filter(Files::isRegularFile)
                    .sorted(java.util.Comparator.reverseOrder())
                    .findFirst()
                    .map(path -> path.toAbsolutePath().toString())
                    .orElse(null);
        } catch (Exception _) {
            return null;
        }
    }

    private String pythonLauncher(String localAppData) {
        if (localAppData == null || localAppData.isBlank()) return null;
        java.nio.file.Path launcher = Paths.get(localAppData, "Programs", "Python", "Launcher", "py.exe");
        return Files.isRegularFile(launcher) ? launcher.toAbsolutePath().toString() : null;
    }

    private String executablePath(String command) {
        java.nio.file.Path path = Paths.get(command);
        return Files.exists(path) && Files.isExecutable(path) ? command : null;
    }

    private boolean skipPathDir(String dir) {
        String lower = dir.toLowerCase();
        return dir.isBlank() || lower.contains("\\windowsapps") || lower.contains("/windowsapps");
    }

    private String findInPathDir(String dir, String command, String[] extensions) {
        for (String ext : extensions) {
            try {
                java.nio.file.Path candidate = Paths.get(dir, command + ext);
                if (Files.exists(candidate) && Files.isExecutable(candidate)) {
                    return candidate.toAbsolutePath().toString();
                }
            } catch (Exception _) { /* candidate path not accessible; continue searching */ }
        }
        return null;
    }

    private String runScript(String scriptName, String stdinJson) throws Exception {
        String executable = resolvePythonExecutable();
        String scriptPath = extractor.getScriptPath(scriptName);

        ProcessBuilder pb = new ProcessBuilder(executable, scriptPath);
        pb.redirectErrorStream(false);

        pb.environment().put("PYTHONUTF8", "1");
        pb.environment().put("PYTHONIOENCODING", "utf-8");

        Process process = pb.start();

        CompletableFuture<String> stdoutFuture = CompletableFuture.supplyAsync(() -> {
            try (InputStream in = process.getInputStream()) {
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });

        CompletableFuture<String> stderrFuture = CompletableFuture.supplyAsync(() -> {
            try (InputStream err = process.getErrorStream()) {
                return new String(err.readAllBytes(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });

        try (OutputStreamWriter writer = new OutputStreamWriter(
                process.getOutputStream(), StandardCharsets.UTF_8)) {
            writer.write(stdinJson);
            writer.flush();
        }

        boolean finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
        if (!finished) {
            process.destroyForcibly();
            throw new IllegalStateException("Python script timed out after " + timeoutSeconds + "s: " + scriptName);
        }

        String stdout = stdoutFuture.get(5, TimeUnit.SECONDS);
        String stderr = stderrFuture.get(5, TimeUnit.SECONDS);

        int exitCode = process.exitValue();
        if (!stderr.isBlank()) {
            log.warn("Python stderr from {}: {}", scriptName, stderr.trim());
        }
        if (exitCode != 0) {
            throw new IllegalStateException("Python script exited with code " + exitCode + ": " + scriptName
                    + " | stderr: " + stderr.trim());
        }

        if (stdout.isBlank()) {
            throw new IllegalStateException("Python script returned empty stdout: " + scriptName);
        }

        log.debug("Python {} completed — output length: {} chars", scriptName, stdout.length());
        return stdout;
    }
}
