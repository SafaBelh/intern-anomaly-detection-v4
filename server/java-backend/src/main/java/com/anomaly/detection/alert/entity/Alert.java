package com.anomaly.detection.alert.entity;
import com.anomaly.detection.alert.enums.AlertStatus;
import com.anomaly.detection.series.entity.Anomaly;

import com.anomaly.detection.series.enums.AnomalyType;
import com.anomaly.detection.series.enums.Severity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "ai_alerts", indexes = {
    @Index(name = "idx_alerts_tenant",   columnList = "tenant_id"),
    @Index(name = "idx_alerts_series",   columnList = "series_id"),
    @Index(name = "idx_alerts_status",   columnList = "status")
})

@Getter
@Setter
public class Alert {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "pipeline_id", nullable = false)
    private UUID pipelineId;

    @Column(name = "series_id", nullable = false)
    private UUID seriesId;

    @Column(name = "anomaly_id", insertable = false, updatable = false)
    private UUID anomalyId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "anomaly_id", nullable = false)
    private Anomaly anomaly;

    @Column(name = "document_id")
    private UUID documentId;

    @Enumerated(EnumType.STRING)
    @Column(name = "anomaly_type", nullable = false)
    private AnomalyType anomalyType;

    @Column(name = "score", nullable = false)
    private Double score;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", nullable = false)
    private Severity severity;

    @Column(name = "explanation", columnDefinition = "TEXT")
    private String explanation;

    @Column(name = "detection_date", nullable = false)
    private LocalDate detectionDate;

    @Column(name = "expected_date")
    private LocalDate expectedDate;

    @Column(name = "actual_amount")
    private Double actualAmount;

    @Column(name = "reference_mu")
    private Double referenceMu;

    @Column(name = "max_acceptable")
    private Double maxAcceptable;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private AlertStatus status = AlertStatus.PENDING;

    @Column(name = "connector_id")
    private UUID connectorId;

    @Column(name = "external_id")
    private String externalId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @PrePersist
    public void prePersist() {
        if (anomaly != null) {
            if (seriesId == null) {
                seriesId = anomaly.getSeriesId();
            }
            if (anomalyId == null) {
                anomalyId = anomaly.getId();
            }
        }
    }
}
