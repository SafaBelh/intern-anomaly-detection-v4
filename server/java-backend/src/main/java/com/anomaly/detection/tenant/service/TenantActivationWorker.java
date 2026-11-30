package com.anomaly.detection.tenant.service;

import com.anomaly.detection.tenant.entity.TenantActivationJob;
import com.anomaly.detection.tenant.enums.ActivationJobStatus;
import com.anomaly.detection.tenant.repository.TenantActivationJobRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.Executor;

@Component
public class TenantActivationWorker {

    private static final Logger log = LoggerFactory.getLogger(TenantActivationWorker.class);

    private final TenantActivationJobRepository jobRepository;
    private final TenantActivationService activationService;
    private final TenantActivationStatusService activationStatusService;
    private final Executor activationExecutor;

    public TenantActivationWorker(TenantActivationJobRepository jobRepository,
                                    TenantActivationService activationService,
                                    TenantActivationStatusService activationStatusService,
                                    Executor activationExecutor) {
        this.jobRepository = jobRepository;
        this.activationService = activationService;
        this.activationStatusService = activationStatusService;
        this.activationExecutor = activationExecutor;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void recoverOrphanedJobs() {
        activationStatusService.recoverInterruptedJobs();
    }

    @Scheduled(fixedDelay = 5000)
    public void processPendingActivations() {
        List<TenantActivationJob> pending = jobRepository
            .findByStatusOrderByCreatedAtAsc(ActivationJobStatus.PENDING);

        if (pending.isEmpty()) return;

        log.info("Found {} pending tenant activation jobs", pending.size());

        for (TenantActivationJob job : pending) {

            job.setStatus(ActivationJobStatus.RUNNING);
            jobRepository.save(job);
            try {
                activationExecutor.execute(() -> {
                    try {
                        log.info("Starting tenant activation job {} for tenant {}", job.getId(), job.getTenantId());
                        activationService.runActivation(job.getId());
                    } catch (Throwable e) {

                        log.error("Tenant activation job {} failed: {}", job.getId(), e.getMessage(), e);
                        try {
                            activationStatusService.markJobFailed(job.getId(), e);
                        } catch (Exception persistError) {
                            log.error("Could not mark activation job {} as FAILED: {}",
                                job.getId(), persistError.getMessage(), persistError);
                        }
                    }
                });
            } catch (java.util.concurrent.RejectedExecutionException _) {

                job.setStatus(ActivationJobStatus.PENDING);
                jobRepository.save(job);
                log.warn("Activation executor saturated — job {} re-queued", job.getId());
                break;
            }
        }
    }
}
