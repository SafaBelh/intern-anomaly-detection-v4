package com.anomaly.detection.common.exception;

public class PipelineNotFoundException extends RuntimeException {
    public PipelineNotFoundException(String id) {
        super("Pipeline not found: " + id);
    }
}
