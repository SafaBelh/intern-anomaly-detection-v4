package com.anomaly.detection.common.exception;

public class AnomalyNotFoundException extends RuntimeException {
    public AnomalyNotFoundException(String id) {
        super("Anomaly not found: " + id);
    }
}
