package com.anomaly.detection.feedback.entity;

import com.anomaly.detection.alert.enums.AlertStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ai_feedback", indexes = {
    @Index(name = "idx_feedback_tenant",   columnList = "tenant_id"),
    @Index(name = "idx_feedback_alert",    columnList = "alert_id")
})

@Getter
@Setter
public class Feedback {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "pipeline_id")
    private UUID pipelineId;

    @Column(name = "alert_id", nullable = false)
    private UUID alertId;

    @Column(name = "series_id", nullable = false)
    private UUID seriesId;

    @Enumerated(EnumType.STRING)
    @Column(name = "decision", nullable = false)
    private AlertStatus decision;

    @Column(name = "old_tolerance_pct")
    private Double oldTolerancePct;

    @Column(name = "new_tolerance_pct")
    private Double newTolerancePct;

    @Column(name = "old_tolerance_days")
    private Integer oldToleranceDays;

    @Column(name = "new_tolerance_days")
    private Integer newToleranceDays;

    @Column(name = "comment", columnDefinition = "TEXT")
    private String comment;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}
