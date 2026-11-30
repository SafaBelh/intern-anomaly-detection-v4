package com.anomaly.detection.tenant.service;

import com.anomaly.detection.tenant.dto.TenantActivationJobDTO;
import com.anomaly.detection.tenant.dto.TenantActivationPipelineJobDTO;
import com.anomaly.detection.tenant.dto.TenantErpConnectionDTO;
import com.anomaly.detection.tenant.entity.TenantActivationJob;
import com.anomaly.detection.tenant.entity.TenantActivationPipelineJob;
import com.anomaly.detection.tenant.enums.ActivationJobStatus;
import com.anomaly.detection.tenant.repository.TenantActivationJobRepository;
import com.anomaly.detection.tenant.repository.TenantActivationPipelineJobRepository;
import com.anomaly.detection.document.repository.DocumentRepository;
import com.anomaly.detection.pipeline.repository.PipelineRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class TenantActivationStatusService {

    private static final String KEY_STORED_DOCUMENTS = "storedDocuments";

    private static final Logger log = LoggerFactory.getLogger(TenantActivationStatusService.class);

    private final TenantActivationJobRepository jobRepository;
    private final TenantActivationPipelineJobRepository pipelineJobRepository;
    private final AdminTenantErpConnectionService tenantErpConnectionService;
    private final PipelineRepository pipelineRepository;
    private final DocumentRepository documentRepository;

    public TenantActivationStatusService(TenantActivationJobRepository jobRepository,
                                          TenantActivationPipelineJobRepository pipelineJobRepository,
                                          AdminTenantErpConnectionService tenantErpConnectionService,
                                          PipelineRepository pipelineRepository,
                                          DocumentRepository documentRepository) {
        this.jobRepository = jobRepository;
        this.pipelineJobRepository = pipelineJobRepository;
        this.tenantErpConnectionService = tenantErpConnectionService;
        this.pipelineRepository = pipelineRepository;
        this.documentRepository = documentRepository;
    }

    @Transactional
    public void markJobFailed(UUID jobId, Throwable cause) {
        TenantActivationJob job = jobRepository.findById(jobId).orElse(null);
        if (job == null) return;
        if (job.getStatus() != ActivationJobStatus.PENDING && job.getStatus() != ActivationJobStatus.RUNNING) return;

        String message = cause.getClass().getSimpleName() + ": " + cause.getMessage();
        int failed = 0;
        int completed = 0;
        for (TenantActivationPipelineJob sub : pipelineJobRepository.findByActivationJobId(jobId)) {
            if (sub.getStatus() == ActivationJobStatus.PENDING || sub.getStatus() == ActivationJobStatus.RUNNING) {
                sub.setStatus(ActivationJobStatus.FAILED);
                sub.setErrorMessage(message);
                sub.setFinishedAt(Instant.now());
                pipelineJobRepository.save(sub);
            }
            if (sub.getStatus() == ActivationJobStatus.FAILED) failed++;
            else if (sub.getStatus() == ActivationJobStatus.SUCCESS) completed++;
        }
        job.setStatus(completed > 0 ? ActivationJobStatus.PARTIAL_SUCCESS : ActivationJobStatus.FAILED);
        job.setPipelinesCompleted(completed);
        job.setPipelinesFailed(failed);
        job.setErrorMessage(message);
        job.setFinishedAt(Instant.now());
        jobRepository.save(job);
        tenantErpConnectionService.markActivationFinished(job.getTenantId(), job.getConnectorId(), job.getStatus().name());
        log.error("[ACTIVATION] Job {} marked {} after fatal error: {}", jobId, job.getStatus(), message);
    }

    @Transactional
    public void recoverInterruptedJobs() {
        List<TenantActivationJob> orphans = jobRepository
            .findByStatusOrderByCreatedAtAsc(ActivationJobStatus.RUNNING);
        for (TenantActivationJob job : orphans) {
            for (TenantActivationPipelineJob sub : pipelineJobRepository.findByActivationJobId(job.getId())) {
                if (sub.getStatus() == ActivationJobStatus.RUNNING) {
                    sub.setStatus(ActivationJobStatus.PENDING);
                    sub.setStartedAt(null);
                    sub.setFinishedAt(null);
                    pipelineJobRepository.save(sub);
                }
            }
            job.setStatus(ActivationJobStatus.PENDING);
            job.setStartedAt(null);
            jobRepository.save(job);
            log.warn("[ACTIVATION] Job {} was RUNNING at startup (orphaned by a previous crash) — re-queued", job.getId());
        }
        if (!orphans.isEmpty())
            log.info("[ACTIVATION] {} interrupted activation job(s) re-queued at startup", orphans.size());
    }

    public Map<String, Object> connectorActivationStatus(UUID connectorId) {
        List<TenantErpConnectionDTO> connections = tenantErpConnectionService.getAll(null, connectorId);
        List<Map<String, Object>> rows = new ArrayList<>();
        ActivationCounts counts = new ActivationCounts();
        for (TenantErpConnectionDTO conn : connections) {
            Map<String, Object> row = baseConnectionStatusRow(conn);
            TenantActivationJob job = conn.getLastActivationJobId() != null
                    ? jobRepository.findById(conn.getLastActivationJobId()).orElse(null) : null;
            if (job == null) {
                counts.notStarted++;
                rows.add(row);
                continue;
            }
            appendJobStatus(row, job, counts);
            rows.add(row);
        }
        Map<String, Object> totals = new LinkedHashMap<>();
        totals.put("connections", connections.size());
        totals.put("running", counts.running);
        totals.put("pending", counts.pending);
        totals.put("success", counts.success);
        totals.put("failed", counts.failed);
        totals.put("partial", counts.partial);
        totals.put("notStarted", counts.notStarted);
        totals.put(KEY_STORED_DOCUMENTS, rows.stream()
                .mapToLong(row -> ((Number) row.getOrDefault(KEY_STORED_DOCUMENTS, 0)).longValue())
                .sum());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("rows", rows);
        out.put("totals", totals);
        return out;
    }

    private Map<String, Object> baseConnectionStatusRow(TenantErpConnectionDTO conn) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("connectionId", conn.getId());
        row.put("externalId", conn.getExternalId());
        row.put("tenantId", conn.getTenantId());
        row.put("active", conn.getActive());
        row.put("tenantLabel", conn.getTenantExternalLabel());
        row.put("activationStatus", conn.getActivationStatus());
        row.put(KEY_STORED_DOCUMENTS, storedDocumentCount(conn));
        return row;
    }

    private void appendJobStatus(Map<String, Object> row, TenantActivationJob job, ActivationCounts counts) {
        row.put("jobId", job.getId());
        row.put("jobStatus", job.getStatus() != null ? job.getStatus().name() : null);
        row.put("pipelinesTotal", job.getPipelinesTotal());
        if (job.getStatus() == ActivationJobStatus.RUNNING) {
            row.put("pipelinesCompleted", runningCompletedCount(job));
            counts.running++;
            return;
        }
        row.put("pipelinesCompleted", job.getPipelinesCompleted());
        row.put("pipelinesFailed", job.getPipelinesFailed());
        row.put("totalRowsImported", job.getTotalRowsImported());
        row.put("totalAnomaliesDetected", job.getTotalAnomaliesDetected());
        counts.add(job.getStatus());
    }

    private int runningCompletedCount(TenantActivationJob job) {
        List<TenantActivationPipelineJob> subs = pipelineJobRepository.findByActivationJobId(job.getId());
        return (int) subs.stream()
                .filter(s -> s.getStatus() == ActivationJobStatus.SUCCESS
                        || s.getStatus() == ActivationJobStatus.FAILED)
                .count();
    }

    private static final class ActivationCounts {
        private int running;
        private int pending;
        private int success;
        private int failed;
        private int partial;
        private int notStarted;

        private void add(ActivationJobStatus status) {
            if (status == ActivationJobStatus.PENDING) pending++;
            else if (status == ActivationJobStatus.SUCCESS) success++;
            else if (status == ActivationJobStatus.FAILED) failed++;
            else if (status == ActivationJobStatus.PARTIAL_SUCCESS) partial++;
        }
    }

    private long storedDocumentCount(TenantErpConnectionDTO conn) {
        return pipelineRepository.findAllByTenantIdAndConnectorId(conn.getTenantId(), conn.getConnectorId()).stream()
                .mapToLong(pipeline -> documentRepository.countByTenantIdAndPipelineId(conn.getTenantId(), pipeline.getId()))
                .sum();
    }

    @Transactional(readOnly = true)
    public TenantActivationJobDTO getJob(UUID jobId) {
        TenantActivationJob job = jobRepository.findById(jobId)
            .orElseThrow(() -> new IllegalArgumentException("Activation job introuvable: " + jobId));
        TenantActivationJobDTO dto = toDTO(job);
        List<TenantActivationPipelineJob> subJobs = pipelineJobRepository.findByActivationJobId(jobId);
        dto.setSubJobs(subJobs.stream().map(this::toSubDTO).toList());
        return dto;
    }

    @Transactional
    public void retryFailed(UUID jobId) {
        TenantActivationJob job = jobRepository.findById(jobId)
            .orElseThrow(() -> new IllegalArgumentException("Activation job introuvable: " + jobId));

        if (job.getStatus() == ActivationJobStatus.RUNNING || job.getStatus() == ActivationJobStatus.PENDING)
            throw new IllegalStateException("Le job est déjà en cours ou en attente");

        List<TenantActivationPipelineJob> failedSubs = pipelineJobRepository
            .findByActivationJobIdAndStatus(jobId, ActivationJobStatus.FAILED);

        if (failedSubs.isEmpty()) {
            log.info("[ACTIVATION] No failed sub-jobs to retry for job {}", jobId);
            return;
        }

        for (TenantActivationPipelineJob subJob : failedSubs) {
            subJob.setStatus(ActivationJobStatus.PENDING);
            subJob.setErrorMessage(null);
            subJob.setStartedAt(null);
            subJob.setFinishedAt(null);
            pipelineJobRepository.save(subJob);
        }

        job.setStatus(ActivationJobStatus.PENDING);
        job.setStartedAt(null);
        job.setFinishedAt(null);
        jobRepository.save(job);

        log.info("[ACTIVATION] Job {} reset to PENDING with {} failed sub-jobs queued for retry",
            jobId, failedSubs.size());
    }

    private TenantActivationJobDTO toDTO(TenantActivationJob entity) {
        TenantActivationJobDTO dto = new TenantActivationJobDTO();
        dto.setId(entity.getId());
        dto.setTenantId(entity.getTenantId());
        dto.setConnectorId(entity.getConnectorId());
        dto.setExternalId(entity.getExternalId());
        dto.setStatus(entity.getStatus());
        dto.setCreatedAt(entity.getCreatedAt());
        dto.setStartedAt(entity.getStartedAt());
        dto.setFinishedAt(entity.getFinishedAt());
        dto.setPipelinesTotal(entity.getPipelinesTotal());
        dto.setPipelinesCompleted(entity.getPipelinesCompleted());
        dto.setPipelinesFailed(entity.getPipelinesFailed());
        dto.setTotalRowsImported(entity.getTotalRowsImported());
        dto.setTotalRowsSkipped(entity.getTotalRowsSkipped());
        dto.setTotalAnomaliesDetected(entity.getTotalAnomaliesDetected());
        dto.setTotalAlertsCreated(entity.getTotalAlertsCreated());
        dto.setTotalSeriesBuilt(entity.getTotalSeriesBuilt());
        dto.setErrorMessage(entity.getErrorMessage());
        return dto;
    }

    private TenantActivationPipelineJobDTO toSubDTO(TenantActivationPipelineJob entity) {
        TenantActivationPipelineJobDTO dto = new TenantActivationPipelineJobDTO();
        dto.setId(entity.getId());
        dto.setPipelineId(entity.getPipelineId());
        dto.setTemplateKey(entity.getTemplateKey());
        dto.setStatus(entity.getStatus());
        dto.setRowsImported(entity.getRowsImported());
        dto.setRowsSkipped(entity.getRowsSkipped());
        dto.setAnomaliesDetected(entity.getAnomaliesDetected());
        dto.setAlertsCreated(entity.getAlertsCreated());
        dto.setSeriesBuilt(entity.getSeriesBuilt());
        dto.setStartedAt(entity.getStartedAt());
        dto.setFinishedAt(entity.getFinishedAt());
        dto.setErrorMessage(entity.getErrorMessage());
        return dto;
    }
}
