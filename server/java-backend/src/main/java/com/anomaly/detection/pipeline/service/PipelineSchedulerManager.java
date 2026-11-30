package com.anomaly.detection.pipeline.service;

import com.anomaly.detection.config.TenantContext;
import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.pipeline.enums.PipelineStatus;
import com.anomaly.detection.pipeline.enums.ScheduleMode;
import com.anomaly.detection.engine.executor.PipelineExecutor;
import com.anomaly.detection.pipeline.repository.PipelineRepository;
import tools.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.Trigger;
import org.springframework.scheduling.support.CronTrigger;
import org.springframework.scheduling.support.PeriodicTrigger;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;

@Service
public class PipelineSchedulerManager {

    private static final Logger log = LoggerFactory.getLogger(PipelineSchedulerManager.class);

    private final TaskScheduler taskScheduler;
    private final PipelineExecutor pipelineExecutor;
    private final PipelineRepository pipelineRepository;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;

    private final Map<UUID, ScheduledFuture<?>> scheduledTasks = new ConcurrentHashMap<>();

    public PipelineSchedulerManager(TaskScheduler taskScheduler,
                                    PipelineExecutor pipelineExecutor,
                                    PipelineRepository pipelineRepository,
                                    ObjectMapper objectMapper,
                                    PlatformTransactionManager transactionManager) {
        this.taskScheduler = taskScheduler;
        this.pipelineExecutor = pipelineExecutor;
        this.pipelineRepository = pipelineRepository;
        this.objectMapper = objectMapper;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @EventListener(ContextRefreshedEvent.class)
    public void initializeSchedulers() {
        log.info("Initializing dynamic pipeline schedulers at startup...");
        try {
            List<Pipeline> activePipelines = pipelineRepository.findAllByStatus(PipelineStatus.ACTIVE);
            log.info("Found {} active pipelines to evaluate for scheduling.", activePipelines.size());
            for (Pipeline pipeline : activePipelines) {
                scheduleStartupPipeline(pipeline);
            }
            log.info("Dynamic pipeline schedulers initialization complete.");
        } catch (Exception e) {
            log.error("Failed to query active pipelines for scheduler initialization", e);
        }
    }

    private void scheduleStartupPipeline(Pipeline pipeline) {
        try {
            schedulePipeline(pipeline);
        } catch (Exception e) {
            log.error("Failed to schedule pipeline {} at startup: {}", pipeline.getId(), e.getMessage(), e);
        }
    }

    public synchronized void schedulePipeline(Pipeline pipeline) {

        unschedulePipeline(pipeline.getId());

        if (pipeline.getStatus() != PipelineStatus.ACTIVE) {
            log.info("Pipeline {} is not ACTIVE (status: {}). Skipping scheduling.", pipeline.getId(), pipeline.getStatus());
            return;
        }

        PipelineConfigDTO config = deserializeConfig(pipeline);
        if (config == null || config.getSchedule() == null) {
            log.info("Pipeline {} has no scheduling configuration. Defaulting to MANUAL.", pipeline.getId());
            return;
        }

        ScheduleMode mode = config.getSchedule().getMode();
        if (mode == null || mode == ScheduleMode.MANUAL) {
            log.info("Pipeline {} is set to MANUAL mode. Skipping scheduling.", pipeline.getId());
            return;
        }

        Trigger trigger = triggerFor(pipeline, config, mode);
        if (trigger == null) return;

        UUID tenantId = pipeline.getTenantId();
        Runnable task = scheduledTask(pipeline, tenantId);

        ScheduledFuture<?> future = taskScheduler.schedule(task, trigger);
        scheduledTasks.put(pipeline.getId(), future);
        log.info("Successfully scheduled pipeline {} for tenant {} with mode {} (Trigger rhythm applied).",
                pipeline.getId(), tenantId, mode);
    }

    private Trigger triggerFor(Pipeline pipeline, PipelineConfigDTO config, ScheduleMode mode) {
        return switch (mode) {
            case CRON -> cronTrigger(pipeline, config.getSchedule().getCron());
            case POLLING -> pollingTrigger(pipeline, config.getSchedule().getIntervalMinutes());
            default -> {
                log.warn("Pipeline {} has unknown schedule mode: {}. Skipping scheduling.", pipeline.getId(), mode);
                yield null;
            }
        };
    }

    private Trigger cronTrigger(Pipeline pipeline, String cronExpr) {
        if (cronExpr == null || cronExpr.isBlank()) {
            log.warn("Pipeline {} is set to CRON mode but cron expression is empty. Skipping scheduling.", pipeline.getId());
            return null;
        }
        return new CronTrigger(cronExpr);
    }

    private Trigger pollingTrigger(Pipeline pipeline, Integer interval) {
        if (interval == null || interval <= 0) {
            log.warn("Pipeline {} is set to POLLING mode but interval: {} is invalid. Skipping scheduling.", pipeline.getId(), interval);
            return null;
        }
        Duration period = Duration.ofMinutes(interval);
        PeriodicTrigger periodic = new PeriodicTrigger(period);
        java.time.Instant lastRun = pipeline.getLastRunAt();
        Duration initialDelay = initialDelay(period, lastRun);
        periodic.setInitialDelay(initialDelay);
        log.info("Pipeline {} POLLING every {} min; first run in {} (lastRunAt={})",
                pipeline.getId(), interval, initialDelay, lastRun);
        return periodic;
    }

    private Duration initialDelay(Duration period, java.time.Instant lastRun) {
        if (lastRun == null) return period;
        long secsUntilDue = Duration.between(java.time.Instant.now(), lastRun.plus(period)).getSeconds();
        return secsUntilDue > 0 ? Duration.ofSeconds(secsUntilDue) : period;
    }

    private Runnable scheduledTask(Pipeline pipeline, UUID tenantId) {
        return () -> {
            log.info("Starting background scheduled execution for pipeline: {} (tenant: {})", pipeline.getId(), tenantId);
            try {
                TenantContext.setTenantId(tenantId);
                TenantContext.setConnectorId(pipeline.getConnectorId());
                TenantContext.setExternalId(pipeline.getExternalId());
                transactionTemplate.executeWithoutResult(status -> pipelineExecutor.execute(pipeline, tenantId));
                log.info("Finished background scheduled execution for pipeline: {}", pipeline.getId());
            } catch (Exception e) {
                log.error("Error executing background scheduled pipeline {}: {}", pipeline.getId(), e.getMessage(), e);
            } finally {
                TenantContext.clear();
            }
        };
    }

    public synchronized void unschedulePipeline(UUID pipelineId) {
        ScheduledFuture<?> future = scheduledTasks.remove(pipelineId);
        if (future != null) {
            future.cancel(true);
            log.info("Successfully unscheduled pipeline {}.", pipelineId);
        }
    }

    private PipelineConfigDTO deserializeConfig(Pipeline pipeline) {
        try {
            if (pipeline.getConfigJson() == null || pipeline.getConfigJson().isBlank()) {
                return new PipelineConfigDTO();
            }
            return objectMapper.readValue(pipeline.getConfigJson(), PipelineConfigDTO.class);
        } catch (Exception e) {
            log.error("Failed to deserialize pipeline config for pipeline {}", pipeline.getId(), e);
            return null;
        }
    }
}
