package com.anomaly.detection.engine.run;

import com.anomaly.detection.alert.repository.AlertRepository;
import com.anomaly.detection.document.entity.Document;
import com.anomaly.detection.document.enums.DocumentStatus;
import com.anomaly.detection.document.dto.DocumentDTO;
import com.anomaly.detection.document.repository.DocumentRepository;
import com.anomaly.detection.engine.adapter.AdapterContext;
import com.anomaly.detection.engine.adapter.DataSourceAdapter;
import com.anomaly.detection.engine.normalizer.DocumentNormalizer;
import com.anomaly.detection.engine.normalizer.NormalizationResult;
import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.pipeline.entity.PipelineRunLog;
import com.anomaly.detection.pipeline.enums.PipelineRunLogStatus;
import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import com.anomaly.detection.series.repository.AnomalyRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
public class ProvisionalReconciler {

    private static final Logger log = LoggerFactory.getLogger(ProvisionalReconciler.class);

    private final DocumentRepository documentRepository;
    private final AdapterContext adapterContext;
    private final DocumentNormalizer normalizer;
    private final AnomalyRepository anomalyRepository;
    private final AlertRepository alertRepository;
    private final RunLogFactory runLogFactory;

    private static final class ReconcileBuckets {
        final List<UUID> toRemove = new ArrayList<>();
        final List<DocumentDTO> refresh = new ArrayList<>();
    }

    private static final class ClassifyContext {
        Set<String> provisionalStatuses;
        Set<String> finalStatuses;
        UUID runId;
        UUID tenantId;
        List<PipelineRunLog> auditBatch;
    }

    public ProvisionalReconciler(DocumentRepository documentRepository,
                                 AdapterContext adapterContext,
                                 DocumentNormalizer normalizer,
                                 AnomalyRepository anomalyRepository,
                                 AlertRepository alertRepository,
                                 RunLogFactory runLogFactory) {
        this.documentRepository = documentRepository;
        this.adapterContext = adapterContext;
        this.normalizer = normalizer;
        this.anomalyRepository = anomalyRepository;
        this.alertRepository = alertRepository;
        this.runLogFactory = runLogFactory;
    }

    public Result reconcile(Pipeline pipeline, UUID tenantId, PipelineConfigDTO config,
                            UUID runId, List<PipelineRunLog> auditBatch) {

        if (config.getSourceKeyColumn() == null || config.getSourceKeyColumn().isBlank()) {
            return Result.EMPTY;
        }

        List<Document> provisional =
                documentRepository.findAllByTenantIdAndPipelineIdAndIsFinalFalseAndIgnoredFalse(tenantId, pipeline.getId());
        if (provisional.isEmpty()) {
            return Result.EMPTY;
        }

        List<String> keys = sourceKeys(provisional);
        if (keys.isEmpty()) {
            return Result.EMPTY;
        }

        List<Map<String, String>> rows = fetchCurrentRows(pipeline, config, keys);
        if (rows == null) return Result.EMPTY;
        ReconcileBuckets buckets = classify(provisional, currentByKey(rows, config), config, runId, tenantId, auditBatch);
        int removed = removeRejected(buckets.toRemove, tenantId, pipeline.getId());
        return new Result(removed, buckets.refresh);
    }

    private List<String> sourceKeys(List<Document> provisional) {
        return provisional.stream()
                .map(Document::getSourceKey)
                .filter(k -> k != null && !k.isBlank())
                .distinct()
                .toList();
    }

    private List<Map<String, String>> fetchCurrentRows(Pipeline pipeline, PipelineConfigDTO config, List<String> keys) {
        try {
            DataSourceAdapter adapter = adapterContext.getAdapter(pipeline.getSourceType());
            return adapter.fetchByKeys(pipeline, config, keys);
        } catch (UnsupportedOperationException _) {
            log.info("Reconcile skipped for pipeline {}: source type {} has no key fetch",
                    pipeline.getId(), pipeline.getSourceType());
            return null;
        }
    }

    private Map<String, DocumentDTO> currentByKey(List<Map<String, String>> rows, PipelineConfigDTO config) {
        NormalizationResult normalized = normalizer.normalizeAll(rows, config);
        Map<String, DocumentDTO> currentByKey = new HashMap<>();
        for (DocumentDTO dto : normalized.getValidDocuments()) {
            if (dto.getSourceKey() != null) currentByKey.put(dto.getSourceKey(), dto);
        }
        return currentByKey;
    }

    private ReconcileBuckets classify(List<Document> provisional, Map<String, DocumentDTO> currentByKey,
            PipelineConfigDTO config, UUID runId, UUID tenantId, List<PipelineRunLog> auditBatch) {
        ReconcileBuckets buckets = new ReconcileBuckets();
        ClassifyContext context = new ClassifyContext();
        context.provisionalStatuses = statuses(config.getProvisionalStatuses());
        context.finalStatuses = statuses(config.getFinalStatuses());
        context.runId = runId;
        context.tenantId = tenantId;
        context.auditBatch = auditBatch;
        for (Document doc : provisional) {
            classifyDocument(buckets, doc, currentByKey.get(doc.getSourceKey()), context);
        }
        return buckets;
    }

    private Set<String> statuses(List<String> statuses) {
        return new HashSet<>(statuses != null ? statuses : List.of());
    }

    private void classifyDocument(ReconcileBuckets buckets, Document doc, DocumentDTO current, ClassifyContext context) {
        if (current == null) {
            buckets.toRemove.add(doc.getId());
            context.auditBatch.add(runLogFactory.buildDetailedLog(context.runId, context.tenantId, dtoOf(doc),
                    PipelineRunLogStatus.SKIPPED, "RECONCILE_REMOVED",
                    "Document provisoire absent de la source (supprimé) — retiré"));
            return;
        }
        if (stillTracked(current, context.provisionalStatuses, context.finalStatuses)) {
            buckets.refresh.add(current);
        } else {
            buckets.toRemove.add(doc.getId());
            context.auditBatch.add(runLogFactory.buildDetailedLog(context.runId, context.tenantId, current,
                    PipelineRunLogStatus.SKIPPED, "RECONCILE_REJECTED",
                    "Document provisoire rejeté à la source (statut=" + current.getSourceStatus() + ") — retiré"));
        }
    }

    private boolean stillTracked(DocumentDTO current, Set<String> provisionalStatuses, Set<String> finalStatuses) {
        String status = current.getSourceStatus();
        return status != null && (provisionalStatuses.contains(status) || finalStatuses.contains(status));
    }

    private int removeRejected(List<UUID> toRemove, UUID tenantId, UUID pipelineId) {
        if (toRemove.isEmpty()) return 0;
        for (UUID id : toRemove) {
            anomalyRepository.deleteAllByTenantIdAndDocumentId(tenantId, id);
            alertRepository.deleteAllByTenantIdAndDocumentId(tenantId, id);
        }
        documentRepository.markIgnoredWithStatus(toRemove, tenantId,
                DocumentStatus.REJECTED, "Rejeté ou supprimé à la source");
        log.info("Reconcile pipeline {}: soft-removed {} provisional document(s) rejected/deleted at source",
                pipelineId, toRemove.size());
        return toRemove.size();
    }

    private DocumentDTO dtoOf(Document doc) {
        DocumentDTO dto = new DocumentDTO();
        dto.setGroupKey(doc.getGroupKey());
        dto.setSourceKey(doc.getSourceKey());
        dto.setAmount(doc.getAmount());
        dto.setDate(doc.getDate());
        return dto;
    }

    public record Result(int removed, List<DocumentDTO> refresh) {
        static final Result EMPTY = new Result(0, List.of());
    }
}
