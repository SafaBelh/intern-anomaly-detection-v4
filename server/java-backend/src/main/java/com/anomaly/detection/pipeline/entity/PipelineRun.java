package com.anomaly.detection.pipeline.entity;
import com.anomaly.detection.pipeline.enums.PipelineRunStatus;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ai_pipeline_runs", indexes = {
    @Index(name = "idx_runs_tenant",   columnList = "tenant_id"),
    @Index(name = "idx_runs_pipeline", columnList = "pipeline_id")
})

@Getter
@Setter
public class PipelineRun {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "pipeline_id", nullable = false)
    private UUID pipelineId;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private PipelineRunStatus status;

    @Column(name = "documents_imported")
    private Integer documentsImported = 0;

    @Column(name = "documents_skipped")
    private Integer documentsSkipped = 0;

    @Column(name = "documents_duplicates")
    private Integer documentsDuplicates = 0;

    @Column(name = "documents_filtered")
    private Integer documentsFiltered = 0;

    @Column(name = "anomalies_detected")
    private Integer anomaliesDetected = 0;

    @Column(name = "alerts_created")
    private Integer alertsCreated = 0;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "analysis_engine")
    private String analysisEngine;

    @Column(name = "python_executable")
    private String pythonExecutable;

    @Column(name = "engine_error", columnDefinition = "TEXT")
    private String engineError;

    @Column(name = "config_version")
    private Integer configVersion;
}
