package com.anomaly.detection.common.exception;

public class AlertNotFoundException extends RuntimeException {
    public AlertNotFoundException(String id) {
        super("Alert not found: " + id);
    }
}
