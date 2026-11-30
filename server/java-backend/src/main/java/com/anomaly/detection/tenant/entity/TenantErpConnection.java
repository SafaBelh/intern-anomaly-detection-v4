package com.anomaly.detection.tenant.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ai_tenant_erp_connections",
       uniqueConstraints = {
           @UniqueConstraint(columnNames = {"tenant_id", "connector_id"}),
           @UniqueConstraint(columnNames = {"connector_id", "external_id"})
       })

@Getter
@Setter
public class TenantErpConnection {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "connector_id", nullable = false)
    private UUID connectorId;

    @Column(name = "external_id", nullable = false)
    private String externalId;

    @Column(name = "active", nullable = false)
    private Boolean active = true;

    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;

    @Column(name = "tenant_external_label")
    private String tenantExternalLabel;

    @Column(name = "activation_status")
    private String activationStatus;

    @Column(name = "last_activation_job_id")
    private UUID lastActivationJobId;

    @Column(name = "last_synced_at")
    private Instant lastSyncedAt;

    @Column(name = "processed_templates_json", columnDefinition = "TEXT")
    private String processedTemplatesJson;

    @Column(name = "budget_template_json", columnDefinition = "TEXT")
    private String budgetTemplateJson;

    @Column(name = "group_by_overrides_json", columnDefinition = "TEXT")
    private String groupByOverridesJson;

    @Column(name = "source_jdbc_url", columnDefinition = "TEXT")
    @Convert(converter = com.anomaly.detection.security.AttributeEncryptor.class)
    private String sourceJdbcUrl;

    @Column(name = "source_jdbc_username")
    private String sourceJdbcUsername;

    @Column(name = "source_jdbc_password", columnDefinition = "TEXT")
    @Convert(converter = com.anomaly.detection.security.AttributeEncryptor.class)
    private String sourceJdbcPassword;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}
