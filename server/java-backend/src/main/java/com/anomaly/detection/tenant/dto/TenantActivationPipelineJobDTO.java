package com.anomaly.detection.tenant.dto;

import com.anomaly.detection.tenant.enums.ActivationJobStatus;
import lombok.Data;
import java.time.Instant;
import java.util.UUID;

@Data
public class TenantActivationPipelineJobDTO {
    private UUID id;
    private UUID pipelineId;
    private String templateKey;
    private ActivationJobStatus status;
    private Integer rowsImported;
    private Integer rowsSkipped;
    private Integer anomaliesDetected;
    private Integer alertsCreated;
    private Integer seriesBuilt;
    private Instant startedAt;
    private Instant finishedAt;
    private String errorMessage;
}
