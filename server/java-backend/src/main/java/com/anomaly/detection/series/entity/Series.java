package com.anomaly.detection.series.entity;
import com.anomaly.detection.series.enums.SeriesState;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "ai_series", indexes = {
    @Index(name = "idx_series_tenant",   columnList = "tenant_id"),
    @Index(name = "idx_series_group_key", columnList = "group_key"),
    @Index(name = "idx_series_pipeline", columnList = "pipeline_id")
})
@Getter
@Setter
public class Series {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "pipeline_id", nullable = false)
    private UUID pipelineId;

    @Column(name = "group_key", nullable = false)
    private String groupKey;

    @Column(name = "group_label")
    private String groupLabel;

    @Column(name = "group_cols", nullable = false, columnDefinition = "TEXT")
    private String groupCols;

    @Column(name = "group_key_extras", columnDefinition = "TEXT")
    private String groupKeyExtras;

    @Column(name = "n", nullable = false)
    private Integer n;

    @Column(name = "mu", nullable = false)
    private Double mu;

    @Column(name = "sigma", nullable = false)
    private Double sigma = 0.0;

    @Column(name = "cv", nullable = false)
    private Double cv = 0.0;

    @Column(name = "median_gap_days")
    private Integer medianGapDays;

    @Column(name = "last_date")
    private LocalDate lastDate;

    @Column(name = "last_received_date")
    private LocalDate lastReceivedDate;

    @Column(name = "last_validated_date")
    private LocalDate lastValidatedDate;

    @Column(name = "monthly_mu", columnDefinition = "TEXT")
    private String monthlyMu;

    @Column(name = "use_seasonality", nullable = false)
    private Boolean useSeasonality = false;

    @Column(name = "tolerance_pct", nullable = false)
    private Double tolerancePct = 10.0;

    @Column(name = "tolerance_days", nullable = false)
    private Integer toleranceDays = 10;

    @Column(name = "forecast_start_today", nullable = false)
    private Boolean forecastStartToday = false;

    @Column(name = "connector_id")
    private UUID connectorId;

    @Column(name = "external_id")
    private String externalId;

    @Column(name = "active", nullable = false)
    private Boolean active = true;

    @Enumerated(EnumType.STRING)
    @Column(name = "state", length = 16, nullable = false)
    private SeriesState state = SeriesState.READY;

    @Column(name = "updated_at")
    private Instant updatedAt = Instant.now();

    @PreUpdate
    public void preUpdate() {
        this.updatedAt = Instant.now();
    }
}
