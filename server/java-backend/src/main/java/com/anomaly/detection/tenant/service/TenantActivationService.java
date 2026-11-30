package com.anomaly.detection.tenant.service;

import com.anomaly.detection.connector.entity.ErpConnector;
import com.anomaly.detection.connector.repository.ErpConnectorRepository;
import com.anomaly.detection.connector.service.ErpConnectorService;
import com.anomaly.detection.pipeline.dto.config.PipelineTemplateDTO;
import com.anomaly.detection.tenant.enums.ActivationJobStatus;
import com.anomaly.detection.tenant.entity.TenantActivationJob;
import com.anomaly.detection.tenant.entity.TenantActivationPipelineJob;
import com.anomaly.detection.tenant.dto.TenantActivationJobDTO;
import com.anomaly.detection.tenant.dto.TenantErpConnectionDTO;
import com.anomaly.detection.tenant.repository.TenantActivationJobRepository;
import com.anomaly.detection.tenant.repository.TenantActivationPipelineJobRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class TenantActivationService {

    private static final String KEY_REASON = "reason";

    private static final Logger log = LoggerFactory.getLogger(TenantActivationService.class);

    private final TenantActivationJobRepository jobRepository;
    private final TenantActivationPipelineJobRepository pipelineJobRepository;
    private final ErpConnectorRepository erpConnectorRepository;
    private final ErpConnectorService erpConnectorService;
    private final AdminTenantErpConnectionService tenantErpConnectionService;
    private final TenantActivationRunner activationRunner;

    public TenantActivationService(TenantActivationJobRepository jobRepository,
                                   TenantActivationPipelineJobRepository pipelineJobRepository,
                                   ErpConnectorRepository erpConnectorRepository,
                                   ErpConnectorService erpConnectorService,
                                   AdminTenantErpConnectionService tenantErpConnectionService,
                                   TenantActivationRunner activationRunner) {
        this.jobRepository = jobRepository;
        this.pipelineJobRepository = pipelineJobRepository;
        this.erpConnectorRepository = erpConnectorRepository;
        this.erpConnectorService = erpConnectorService;
        this.tenantErpConnectionService = tenantErpConnectionService;
        this.activationRunner = activationRunner;
    }

    @Transactional
    public TenantActivationJobDTO createActivationJob(UUID tenantId, UUID connectorId, String externalId) {
        ErpConnector erp = erpConnectorRepository.findById(connectorId)
                .orElseThrow(() -> new IllegalArgumentException("Connecteur introuvable: " + connectorId));

        Map<String, PipelineTemplateDTO> templates = erpConnectorService.getPipelineTemplates(connectorId);
        if (templates.isEmpty())
            throw new IllegalArgumentException("Aucun template configuré sur le connecteur '" + erp.getName() + "'");

        List<String> enabledTemplateKeys = templates.entrySet().stream()
                .filter(e -> Boolean.TRUE.equals(e.getValue().getEnabled()))
                .map(Map.Entry::getKey)
                .toList();

        if (enabledTemplateKeys.isEmpty())
            throw new IllegalArgumentException("Aucun template actif sur le connecteur '" + erp.getName() + "'");

        erpConnectorService.validateExternalTenantExists(connectorId, externalId);

        List<Map<String, Object>> validationErrors = erpConnectorService.validateEnabledPipelineTemplates(connectorId);
        if (!validationErrors.isEmpty()) {
            String detail = validationErrors.stream()
                    .map(e -> e.get("templateKey") + " : " + e.get("message"))
                    .collect(java.util.stream.Collectors.joining(" ; "));
            throw new IllegalArgumentException("Pipelines invalides — déploiement bloqué : " + detail);
        }

        TenantActivationJob job = new TenantActivationJob();
        job.setTenantId(tenantId);
        job.setConnectorId(connectorId);
        job.setExternalId(externalId);
        job.setStatus(ActivationJobStatus.PENDING);
        job.setPipelinesTotal(enabledTemplateKeys.size());
        job = jobRepository.save(job);

        for (String templateKey : enabledTemplateKeys) {
            TenantActivationPipelineJob subJob = new TenantActivationPipelineJob();
            subJob.setActivationJobId(job.getId());
            subJob.setTemplateKey(templateKey);
            subJob.setStatus(ActivationJobStatus.PENDING);
            pipelineJobRepository.save(subJob);
        }

        log.info("Created tenant activation job {} for tenant {} on connector {}: {} templates",
                job.getId(), tenantId, connectorId, enabledTemplateKeys.size());
        return toDTO(job);
    }

    public void runActivation(UUID jobId) {
        activationRunner.runActivation(jobId);
    }

    public Map<String, Object> bulkActivate(UUID connectorId, List<String> externalIds) {
        List<TenantErpConnectionDTO> connections = tenantErpConnectionService.getAll(null, connectorId);
        List<Map<String, Object>> started = new ArrayList<>();
        List<Map<String, Object>> skipped = new ArrayList<>();
        for (TenantErpConnectionDTO conn : connections) {
            if (selectedExternalId(externalIds, conn)) processBulkActivationConnection(connectorId, started, skipped, conn);
        }
        Map<String, Object> out = new java.util.LinkedHashMap<>();
        out.put("startedCount", started.size());
        out.put("skippedCount", skipped.size());
        out.put("started", started);
        out.put("skipped", skipped);
        return out;
    }

    private boolean selectedExternalId(List<String> externalIds, TenantErpConnectionDTO conn) {
        return externalIds == null || externalIds.isEmpty() || externalIds.contains(conn.getExternalId());
    }

    private void processBulkActivationConnection(UUID connectorId, List<Map<String, Object>> started,
            List<Map<String, Object>> skipped, TenantErpConnectionDTO conn) {
        Map<String, Object> entry = bulkActivationEntry(conn);
        if (!Boolean.TRUE.equals(conn.getActive())) {
            skipActivation(skipped, entry, "Connexion désactivée");
            return;
        }
        TenantActivationJob last = lastActivationJob(conn);
        if (activationRunning(last)) {
            entry.put("jobId", last.getId());
            skipActivation(skipped, entry, "Activation déjà en cours");
            return;
        }
        startActivation(connectorId, started, skipped, conn, entry);
    }

    private Map<String, Object> bulkActivationEntry(TenantErpConnectionDTO conn) {
        Map<String, Object> entry = new java.util.LinkedHashMap<>();
        entry.put("connectionId", conn.getId());
        entry.put("externalId", conn.getExternalId());
        entry.put("tenantId", conn.getTenantId());
        return entry;
    }

    private TenantActivationJob lastActivationJob(TenantErpConnectionDTO conn) {
        return conn.getLastActivationJobId() != null
                ? jobRepository.findById(conn.getLastActivationJobId()).orElse(null)
                : null;
    }

    private boolean activationRunning(TenantActivationJob last) {
        return last != null && (last.getStatus() == ActivationJobStatus.PENDING
                || last.getStatus() == ActivationJobStatus.RUNNING);
    }

    private void startActivation(UUID connectorId, List<Map<String, Object>> started,
            List<Map<String, Object>> skipped, TenantErpConnectionDTO conn, Map<String, Object> entry) {
        try {
            TenantActivationJobDTO job = createActivationJob(conn.getTenantId(), connectorId, conn.getExternalId());
            tenantErpConnectionService.markActivationStarted(conn.getId(), job.getId());
            entry.put("jobId", job.getId());
            started.add(entry);
        } catch (Exception e) {
            skipActivation(skipped, entry, e.getMessage());
        }
    }

    private void skipActivation(List<Map<String, Object>> skipped, Map<String, Object> entry, String reason) {
        entry.put(KEY_REASON, reason);
        skipped.add(entry);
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
}
