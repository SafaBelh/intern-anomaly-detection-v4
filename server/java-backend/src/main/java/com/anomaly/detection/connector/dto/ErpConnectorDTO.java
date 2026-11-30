package com.anomaly.detection.connector.dto;

import com.anomaly.detection.connector.enums.ConnectorStatus;
import com.anomaly.detection.connector.enums.ConnectorType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.Instant;
import java.util.UUID;

@Data
public class ErpConnectorDTO {
    private UUID id;

    @NotBlank(message = "Le nom du connecteur est obligatoire.")
    private String name;

    @NotNull(message = "Le type de connecteur est obligatoire.")
    private ConnectorType connectorType;

    @NotBlank(message = "Le type d'authentification est obligatoire.")
    private String authType;

    private ConnectorStatus status;

    @NotBlank(message = "La clé publique est obligatoire.")
    private String publicKey;

    private java.util.Map<String, Object> authConfig;

    private String color;
    private String logo;
    private Instant createdAt;
    private Integer tenantCount;

    private String familyKey;

    private String jdbcUrl;
    private String jdbcUsername;
    private String jdbcPassword;
    private String jdbcDriverClassName;
    private String apiEndpoint;
    private String apiAuthHeader;
    private String apiAuthToken;
    private java.util.List<com.anomaly.detection.pipeline.dto.config.TableConfigDTO> schemaTables;
    private java.util.List<com.anomaly.detection.pipeline.dto.config.JoinConfigDTO> schemaJoins;
    private java.util.List<com.anomaly.detection.pipeline.dto.config.Condition> schemaConditions;
    private com.anomaly.detection.pipeline.dto.config.FieldMappingDTO fieldMapping;
    private java.util.List<com.anomaly.detection.pipeline.dto.config.ExtraFieldDTO> extraFields;
    private String importStatusColumn;
    private java.util.List<String> importStatuses;
    private java.util.List<String> provisionalStatuses;
    private java.util.List<String> finalStatuses;
    private Boolean mappingLocked;
    private String description;
    private String connectionType;
    private java.util.List<String> selectedTables;
    private java.util.Map<String, String> tableRoles;
    private java.util.List<String> budgetSourceTables;
    private java.util.List<com.anomaly.detection.budget.dto.FormulaTokenDTO> budgetFormula;
    private java.util.List<java.util.Map<String, Object>> customPipelines;
    private java.util.List<java.util.Map<String, Object>> tenants;
    private java.util.Map<String, com.anomaly.detection.pipeline.dto.config.PipelineTemplateDTO> pipelineTemplates;
    private com.anomaly.detection.budget.dto.BudgetTemplateDTO budgetTemplate;
    private java.util.Map<String, com.anomaly.detection.tenant.dto.TenantDefaultStatusDTO> tenantDefaults;
    private java.util.Map<String, Object> widgetConfig;
}
