package com.anomaly.detection.tenant.dto;

import lombok.Data;
import java.util.List;
import java.util.UUID;

@Data
public class BulkTenantErpConnectionRequest {
    private UUID connectorId;
    private List<Mapping> mappings;

    @Data
    public static class Mapping {
        private UUID tenantId;
        private String externalId;
        private String tenantExternalLabel;
        private Boolean active = true;
        private String notes;
        private String processedTemplatesJson;

        private java.util.Map<String, java.util.List<String>> groupByOverrides;

        private String sourceJdbcUrl;
        private String sourceJdbcUsername;
        private String sourceJdbcPassword;
    }
}
