package com.anomaly.detection.pipeline.dto;

public record PipelineRunError(int lineNumber, String rawData, String reason) {}
