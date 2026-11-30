package com.anomaly.detection.series.entity;
import com.anomaly.detection.series.enums.AnomalyStatus;
import com.anomaly.detection.series.enums.AnomalyType;
import com.anomaly.detection.series.enums.Severity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ai_anomalies", indexes = {
    @Index(name = "idx_anomalies_tenant",   columnList = "tenant_id"),
    @Index(name = "idx_anomalies_document",  columnList = "document_id"),
    @Index(name = "idx_anomalies_series",   columnList = "series_id")
})

@Getter
@Setter
public class Anomaly {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "document_id")
    private UUID documentId;

    @Column(name = "series_id", nullable = false)
    private UUID seriesId;

    @Column(name = "score", nullable = false)
    private Double score;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", nullable = false)
    private Severity severity;

    @Enumerated(EnumType.STRING)
    @Column(name = "anomaly_type")
    private AnomalyType anomalyType;

    @Column(name = "explanation", columnDefinition = "TEXT")
    private String explanation;

    @Column(name = "reference_mu")
    private Double referenceMu;

    @Column(name = "max_acceptable")
    private Double maxAcceptable;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private AnomalyStatus status = AnomalyStatus.PENDING;

    @Column(name = "detected_at", nullable = false, updatable = false)
    private Instant detectedAt = Instant.now();
}
