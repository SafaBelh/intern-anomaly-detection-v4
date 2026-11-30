package com.anomaly.detection.connector.entity;
import com.anomaly.detection.connector.enums.ConnectorStatus;
import com.anomaly.detection.connector.enums.ConnectorType;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ai_erp_connectors")
@Getter
@Setter
public class ErpConnector {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(unique = true, nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "connector_type", nullable = false)
    private ConnectorType connectorType;

    @Column(name = "auth_type", nullable = false)
    private String authType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private ConnectorStatus status = ConnectorStatus.ACTIVE;

    @Column(name = "public_key", columnDefinition = "TEXT")
    private String publicKey;

    @Column(name = "color")
    private String color;

    @Column(name = "logo")
    private String logo;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Convert(converter = com.anomaly.detection.security.AttributeEncryptor.class)
    @Column(name = "jdbc_url", columnDefinition = "TEXT")
    private String jdbcUrl;

    @Column(name = "jdbc_username")
    private String jdbcUsername;

    @Convert(converter = com.anomaly.detection.security.AttributeEncryptor.class)
    @Column(name = "jdbc_password")
    private String jdbcPassword;

    @Column(name = "jdbc_driver_class")
    private String jdbcDriverClassName;

    @Column(name = "api_endpoint", columnDefinition = "TEXT")
    private String apiEndpoint;

    @Column(name = "api_auth_header")
    private String apiAuthHeader;

    @Convert(converter = com.anomaly.detection.security.AttributeEncryptor.class)
    @Column(name = "api_auth_token", columnDefinition = "TEXT")
    private String apiAuthToken;

    @Column(name = "csv_sources_json", columnDefinition = "TEXT")
    private String csvSourcesJson;

    @Column(name = "schema_tables_json", columnDefinition = "TEXT")
    private String schemaTablesJson;

    @Column(name = "schema_joins_json", columnDefinition = "TEXT")
    private String schemaJoinsJson;

    @Column(name = "schema_conditions_json", columnDefinition = "TEXT")
    private String schemaConditionsJson;

    @Column(name = "field_mapping_json", columnDefinition = "TEXT")
    private String fieldMappingJson;

    @Column(name = "extra_fields_json", columnDefinition = "TEXT")
    private String extraFieldsJson;

    @Column(name = "import_status_column")
    private String importStatusColumn;

    @Column(name = "import_statuses_json", columnDefinition = "TEXT")
    private String importStatusesJson;

    @Column(name = "provisional_statuses_json", columnDefinition = "TEXT")
    private String provisionalStatusesJson;

    @Column(name = "final_statuses_json", columnDefinition = "TEXT")
    private String finalStatusesJson;

    @Column(name = "mapping_locked", nullable = false)
    private Boolean mappingLocked = false;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "connection_type")
    private String connectionType;

    @Column(name = "pipeline_templates_json", columnDefinition = "TEXT")
    private String pipelineTemplatesJson;

    @Column(name = "budget_template_json", columnDefinition = "TEXT")
    private String budgetTemplateJson;

    @Column(name = "tenant_defaults_json", columnDefinition = "TEXT")
    private String tenantDefaultsJson;

    @Column(name = "widget_config_json", columnDefinition = "TEXT")
    private String widgetConfigJson;

    @Column(name = "auth_config_json", columnDefinition = "TEXT")
    private String authConfigJson;

    @Column(name = "family_key", length = 64)
    private String familyKey;
}
