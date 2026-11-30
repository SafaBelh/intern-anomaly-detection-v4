package com.anomaly.detection.pipeline.entity;
import com.anomaly.detection.pipeline.enums.PipelineStatus;
import com.anomaly.detection.pipeline.enums.PipelineKind;
import com.anomaly.detection.pipeline.enums.SourceType;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ai_pipelines", indexes = {
        @Index(name = "idx_pipelines_tenant", columnList = "tenant_id")
})

@Getter
@Setter
public class Pipeline {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "name", nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false)
    private SourceType sourceType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private PipelineStatus status = PipelineStatus.DRAFT;

    @Column(name = "active", nullable = false)
    private Boolean active = true;

    @Column(name = "config_json", nullable = false, columnDefinition = "TEXT")
    private String configJson;

    @Column(name = "config_version")
    private Integer configVersion = 1;

    @Column(name = "last_run_at")
    private Instant lastRunAt;

    @Column(name = "last_cursor_date")
    private java.time.LocalDate lastCursorDate;

    @Column(name = "last_cursor_key")
    private String lastCursorKey;

    @Column(name = "connector_id")
    private UUID connectorId;

    @Column(name = "external_id")
    private String externalId;

    @Column(name = "template_key")
    private String templateKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "pipeline_kind", nullable = false)
    private PipelineKind kind = PipelineKind.FACTURE;

    @Column(name = "is_custom")
    private Boolean isCustom = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }
}
