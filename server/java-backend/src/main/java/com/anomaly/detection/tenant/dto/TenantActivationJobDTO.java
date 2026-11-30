package com.anomaly.detection.tenant.dto;

import com.anomaly.detection.tenant.enums.ActivationJobStatus;
import lombok.Data;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Data
public class TenantActivationJobDTO {
    private UUID id;
    private UUID tenantId;
    private UUID connectorId;
    private String externalId;
    private ActivationJobStatus status;
    private Instant createdAt;
    private Instant startedAt;
    private Instant finishedAt;
    private Integer pipelinesTotal;
    private Integer pipelinesCompleted;
    private Integer pipelinesFailed;
    private Integer totalRowsImported;
    private Integer totalRowsSkipped;
    private Integer totalAnomaliesDetected;
    private Integer totalAlertsCreated;
    private Integer totalSeriesBuilt;
    private String errorMessage;
    private List<TenantActivationPipelineJobDTO> subJobs;
}
