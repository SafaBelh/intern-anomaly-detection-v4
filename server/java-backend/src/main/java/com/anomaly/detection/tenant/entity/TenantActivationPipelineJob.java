package com.anomaly.detection.tenant.entity;
import com.anomaly.detection.tenant.enums.ActivationJobStatus;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ai_tenant_activation_pipeline_jobs", indexes = {
    @Index(name = "idx_pl_jobs_activation", columnList = "activation_job_id"),
    @Index(name = "idx_pl_jobs_status", columnList = "status")
})

@Getter
@Setter
public class TenantActivationPipelineJob {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "activation_job_id", nullable = false)
    private UUID activationJobId;

    @Column(name = "pipeline_id")
    private UUID pipelineId;

    @Column(name = "template_key", nullable = false)
    private String templateKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private ActivationJobStatus status = ActivationJobStatus.PENDING;

    @Column(name = "rows_imported")
    private Integer rowsImported = 0;

    @Column(name = "rows_skipped")
    private Integer rowsSkipped = 0;

    @Column(name = "anomalies_detected")
    private Integer anomaliesDetected = 0;

    @Column(name = "alerts_created")
    private Integer alertsCreated = 0;

    @Column(name = "series_built")
    private Integer seriesBuilt = 0;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;
}
