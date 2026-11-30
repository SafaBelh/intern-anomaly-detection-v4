package com.anomaly.detection.tenant.dto;

import com.anomaly.detection.connector.enums.ConnectorType;
import lombok.Data;

import java.time.Instant;
import java.util.UUID;

@Data
public class TenantErpConnectionDTO {
    private UUID id;
    private UUID tenantId;
    private UUID connectorId;
    private String externalId;
    private Boolean active;
    private String notes;
    private String tenantExternalLabel;
    private String activationStatus;
    private UUID lastActivationJobId;
    private Instant lastSyncedAt;
    private String processedTemplatesJson;
    private String connectorName;
    private String connectorColor;
    private String connectorLogo;
    private ConnectorType connectorType;
    private Instant createdAt;
}
