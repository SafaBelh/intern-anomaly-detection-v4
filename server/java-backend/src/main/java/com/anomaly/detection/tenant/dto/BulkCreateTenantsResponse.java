package com.anomaly.detection.tenant.dto;

import lombok.Data;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

// Per-entry outcome of a bulk tenant create: which entries were created, which already existed
// (idempotent reuse), and which failed — plus the resulting tenant ids so the caller can link them.
@Data
public class BulkCreateTenantsResponse {
    private List<Result> results = new ArrayList<>();
    private int totalRequested;
    private int totalCreated;
    private int totalExisting;
    private int totalFailed;

    @Data
    public static class Result {
        private String externalId;
        private String username;
        private UUID tenantId;   // null only when status = "failed"
        private String name;
        private String status;   // "created" | "existing" | "failed"
        private String reason;   // populated when status = "failed"
    }
}
