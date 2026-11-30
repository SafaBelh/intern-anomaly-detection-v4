package com.anomaly.detection.common.exception;

public class SeriesNotFoundException extends RuntimeException {
    public SeriesNotFoundException(String id) {
        super("Series not found: " + id);
    }
}
