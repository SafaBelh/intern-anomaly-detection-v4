package com.anomaly.detection.pipeline.service;

import com.anomaly.detection.config.TenantContext;
import com.anomaly.detection.engine.executor.PipelineExecutor;
import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.pipeline.enums.PipelineStatus;
import com.anomaly.detection.pipeline.repository.PipelineRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;

@Component
@ConditionalOnProperty(name = "nightly.reconcile.enabled", havingValue = "true")
public class NightlyReconcileScheduler {

    private static final Logger log = LoggerFactory.getLogger(NightlyReconcileScheduler.class);

    private final PipelineRepository pipelineRepository;
    private final PipelineExecutor pipelineExecutor;
    private final TransactionTemplate transactionTemplate;

    public NightlyReconcileScheduler(PipelineRepository pipelineRepository,
                                     PipelineExecutor pipelineExecutor,
                                     PlatformTransactionManager transactionManager) {
        this.pipelineRepository = pipelineRepository;
        this.pipelineExecutor = pipelineExecutor;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Scheduled(cron = "${nightly.reconcile.cron:0 0 23 * * ?}")
    public void reconcileAllActivePipelines() {
        List<Pipeline> active = pipelineRepository.findAllByStatus(PipelineStatus.ACTIVE);
        log.info("Nightly reconcile sweep starting for {} active pipeline(s)", active.size());
        int ok = 0;
        int failed = 0;
        for (Pipeline pipeline : active) {
            UUID tenantId = pipeline.getTenantId();
            try {
                TenantContext.setTenantId(tenantId);
                TenantContext.setConnectorId(pipeline.getConnectorId());
                TenantContext.setExternalId(pipeline.getExternalId());
                transactionTemplate.executeWithoutResult(status -> pipelineExecutor.execute(pipeline, tenantId));
                ok++;
            } catch (Exception e) {
                failed++;
                log.error("Nightly reconcile failed for pipeline {}: {}", pipeline.getId(), e.getMessage(), e);
            } finally {
                TenantContext.clear();
            }
        }
        log.info("Nightly reconcile sweep complete: {} ok, {} failed", ok, failed);
    }
}
