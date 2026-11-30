package com.anomaly.detection.tenant.entity;
import com.anomaly.detection.tenant.enums.ActivationJobStatus;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ai_tenant_activation_jobs", indexes = {
    @Index(name = "idx_act_jobs_tenant", columnList = "tenant_id"),
    @Index(name = "idx_act_jobs_connector", columnList = "connector_id"),
    @Index(name = "idx_act_jobs_status", columnList = "status")
})

@Getter
@Setter
public class TenantActivationJob {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "connector_id", nullable = false)
    private UUID connectorId;

    @Column(name = "external_id", nullable = false)
    private String externalId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private ActivationJobStatus status = ActivationJobStatus.PENDING;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    @Column(name = "pipelines_total")
    private Integer pipelinesTotal = 0;

    @Column(name = "pipelines_completed")
    private Integer pipelinesCompleted = 0;

    @Column(name = "pipelines_failed")
    private Integer pipelinesFailed = 0;

    @Column(name = "total_rows_imported")
    private Integer totalRowsImported = 0;

    @Column(name = "total_rows_skipped")
    private Integer totalRowsSkipped = 0;

    @Column(name = "total_anomalies_detected")
    private Integer totalAnomaliesDetected = 0;

    @Column(name = "total_alerts_created")
    private Integer totalAlertsCreated = 0;

    @Column(name = "total_series_built")
    private Integer totalSeriesBuilt = 0;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "report_json", columnDefinition = "TEXT")
    private String reportJson;
}
