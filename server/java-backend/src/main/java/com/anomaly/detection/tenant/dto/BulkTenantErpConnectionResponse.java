package com.anomaly.detection.tenant.dto;

import lombok.Data;
import java.util.List;
import java.util.UUID;

@Data
public class BulkTenantErpConnectionResponse {
    private List<TenantErpConnectionDTO> created;
    private List<FailedMapping> failed;
    private int totalRequested;
    private int totalCreated;
    private int totalFailed;

    @Data
    public static class FailedMapping {
        private UUID tenantId;
        private String externalId;
        private String reason;
    }
}
