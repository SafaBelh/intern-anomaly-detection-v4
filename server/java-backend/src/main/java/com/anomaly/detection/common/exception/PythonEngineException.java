package com.anomaly.detection.common.exception;

public class PythonEngineException extends RuntimeException {

    public static final String UNAVAILABLE_MESSAGE =
            "Python engine unavailable. Install/configure Python to run series and anomaly detection.";

    private final boolean engineMissing;

    public PythonEngineException(String message, boolean engineMissing) {
        super(message);
        this.engineMissing = engineMissing;
    }

    public PythonEngineException(String message, boolean engineMissing, Throwable cause) {
        super(message, cause);
        this.engineMissing = engineMissing;
    }

    public boolean isEngineMissing() {
        return engineMissing;
    }
}
