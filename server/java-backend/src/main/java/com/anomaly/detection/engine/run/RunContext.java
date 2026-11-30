package com.anomaly.detection.engine.run;

import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.pipeline.entity.PipelineRun;
import com.anomaly.detection.pipeline.entity.PipelineRunLog;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class RunContext {
    public final Pipeline pipeline;
    public final UUID tenantId;
    public final PipelineRun run;
    public final Instant startedAt;
    public final List<PipelineRunLog> auditBatch = new ArrayList<>();

    public RunContext(Pipeline pipeline, UUID tenantId, PipelineRun run, Instant startedAt) {
        this.pipeline = pipeline;
        this.tenantId = tenantId;
        this.run = run;
        this.startedAt = startedAt;
    }
}
