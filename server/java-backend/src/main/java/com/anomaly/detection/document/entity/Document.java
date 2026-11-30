package com.anomaly.detection.document.entity;
import com.anomaly.detection.document.enums.DocumentStatus;
import com.anomaly.detection.document.enums.RecordType;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "ai_documents", indexes = {
    @Index(name = "idx_documents_tenant",   columnList = "tenant_id"),
    @Index(name = "idx_documents_group_key", columnList = "group_key"),
    @Index(name = "idx_documents_budget_axis_key", columnList = "budget_axis_key"),
    @Index(name = "idx_documents_date",     columnList = "document_date"),
    @Index(name = "idx_documents_pipeline", columnList = "pipeline_id"),
    @Index(name = "idx_documents_source_key", columnList = "source_key")
})

@Getter
@Setter
public class Document {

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

    @Column(name = "source_key", nullable = false)
    private String sourceKey;

    @Column(name = "budget_axis_key")
    private String budgetAxisKey;

    @Column(name = "amount", nullable = false)
    private Double amount;

    @Column(name = "document_date", nullable = false)
    private LocalDate date;

    @Enumerated(EnumType.STRING)
    @Column(name = "status")
    private DocumentStatus status;

    @Column(name = "extra_data", columnDefinition = "TEXT")
    private String extraData;

    @Column(name = "is_final", nullable = false, columnDefinition = "boolean default false")
    private boolean isFinal = false;

    @Column(name = "source_status")
    private String sourceStatus;

    @Column(name = "received_date")
    private Instant receivedDate;

    @Column(name = "validation_date")
    private Instant validationDate;

    @Column(name = "source")
    private String source = "WORKFLOW_IMPORT";

    @Column(name = "ignored", nullable = false)
    private boolean ignored = false;

    @Column(name = "ignore_reason")
    private String ignoreReason;

    @Column(name = "created_by", nullable = false)
    private String createdBy = "import";

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "imported_at", nullable = false, updatable = false)
    private Instant importedAt = Instant.now();

    @Column(name = "connector_id")
    private UUID connectorId;

    @Column(name = "external_id")
    private String externalId;

    @Column(name = "series_id")
    private UUID seriesId;

    @Enumerated(EnumType.STRING)
    @Column(name = "record_type", length = 24)
    private RecordType recordType = RecordType.INVOICE;

    private static final String SOURCE_KEY_SEP = String.valueOf((char) 0x1F);

    public static String fingerprint(String groupKey, Double amount, LocalDate date) {
        return (groupKey == null ? "" : groupKey) + SOURCE_KEY_SEP
             + (amount == null ? "" : amount) + SOURCE_KEY_SEP
             + (date == null ? "" : date);
    }

    @PrePersist
    @PreUpdate
    void ensureSourceKey() {
        if (sourceKey == null || sourceKey.isBlank()) {
            sourceKey = fingerprint(groupKey, amount, date);
        }
    }
}
