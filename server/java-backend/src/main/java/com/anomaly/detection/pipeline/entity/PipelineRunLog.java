package com.anomaly.detection.pipeline.entity;
import com.anomaly.detection.pipeline.enums.PipelineRunLogStatus;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ai_pipeline_run_logs", indexes = {
    @Index(name = "idx_run_logs_run", columnList = "run_id")
})

@Getter
@Setter
public class PipelineRunLog {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "run_id", nullable = false)
    private UUID runId;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "raw_summary")
    private String rawSummary;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private PipelineRunLogStatus status;

    @Column(name = "reason", columnDefinition = "TEXT")
    private String reason;

    @Column(name = "errors_json", columnDefinition = "TEXT")
    private String errorsJson;

    @Column(name = "category")
    private String category;

    @Column(name = "group_key")
    private String groupKey;

    @Column(name = "amount")
    private Double amount;

    @Column(name = "document_date")
    private java.time.LocalDate documentDate;

    @Column(name = "raw_data_json", columnDefinition = "TEXT")
    private String rawDataJson;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();
}
