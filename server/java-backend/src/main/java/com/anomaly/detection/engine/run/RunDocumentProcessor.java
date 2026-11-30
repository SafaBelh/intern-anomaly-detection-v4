package com.anomaly.detection.engine.run;

import com.anomaly.detection.document.dto.DocumentDTO;
import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import com.anomaly.detection.document.entity.Document;
import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.pipeline.entity.PipelineRunLog;
import com.anomaly.detection.series.entity.Series;
import com.anomaly.detection.document.enums.DocumentStatus;
import com.anomaly.detection.pipeline.enums.PipelineRunLogStatus;
import com.anomaly.detection.document.enums.RecordType;
import com.anomaly.detection.document.repository.DocumentRepository;
import com.anomaly.detection.series.service.SeriesService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Component
public class RunDocumentProcessor {

    private static final Logger log = LoggerFactory.getLogger(RunDocumentProcessor.class);

    private final DocumentRepository documentRepository;
    private final SeriesService seriesService;
    private final DocumentFactory documentFactory;
    private final RunLogFactory runLogFactory;
    private final SeriesResolver seriesResolver;

    private static final class ProcessState {
        Pipeline pipeline;
        UUID tenantId;
        UUID runId;
        PipelineConfigDTO config;
        RecordType recordType;
        List<PipelineRunLog> auditBatch;
        List<String> groupCols;
        List<String> allowedStatuses;
        boolean hasStatusFilter;
        int imported;
        int dedupSkipped;
        int statusSkipped;
        List<DocumentScorer.ScoringContext> toScore = new ArrayList<>();
        List<Document> documentsToSave = new ArrayList<>();
        Map<UUID, Series> seriesToSave = new HashMap<>();
        List<Series> allSeries;
        Map<String, Document> existingBySourceKey;
        Set<String> seenSourceKeysInBatch;
        Map<UUID, Series> seriesById = new HashMap<>();

        Result result() {
            return new Result(imported, dedupSkipped, statusSkipped, toScore, documentsToSave, seriesToSave);
        }
    }

    public RunDocumentProcessor(DocumentRepository documentRepository,
                               SeriesService seriesService,
                               DocumentFactory documentFactory,
                               RunLogFactory runLogFactory,
                               SeriesResolver seriesResolver) {
        this.documentRepository = documentRepository;
        this.seriesService = seriesService;
        this.documentFactory = documentFactory;
        this.runLogFactory = runLogFactory;
        this.seriesResolver = seriesResolver;
    }

    public Result process(List<DocumentDTO> documentDTOs,
                          Pipeline pipeline,
                          UUID tenantId,
                          UUID runId,
                           PipelineConfigDTO config,
                           RecordType recordType,
                           List<PipelineRunLog> auditBatch) {
        ProcessState state = newState(pipeline, tenantId, runId, config, recordType, auditBatch);

        for (DocumentDTO dto : documentDTOs) {
            processDto(state, dto);
        }

        return state.result();
    }

    private ProcessState newState(Pipeline pipeline, UUID tenantId, UUID runId,
            PipelineConfigDTO config, RecordType recordType, List<PipelineRunLog> auditBatch) {
        ProcessState state = new ProcessState();
        state.pipeline = pipeline;
        state.tenantId = tenantId;
        state.runId = runId;
        state.config = config;
        state.recordType = recordType;
        state.auditBatch = auditBatch;
        state.groupCols = groupCols(config);
        state.allowedStatuses = config.effectiveImportStatuses();
        String statusCol = config.getImportStatusColumn();
        state.hasStatusFilter = statusCol != null && !statusCol.isBlank()
                && state.allowedStatuses != null && !state.allowedStatuses.isEmpty();
        state.allSeries = seriesService.getAllEntitiesForPipeline(pipeline.getId(), tenantId);
        DeduplicationIndex dedupIndex = DeduplicationIndex.fromExisting(
                documentRepository.findAllByTenantIdAndPipelineId(tenantId, pipeline.getId()));
        state.existingBySourceKey = dedupIndex.existingBySourceKey;
        state.seenSourceKeysInBatch = dedupIndex.seenSourceKeysInBatch;
        for (Series s : state.allSeries) state.seriesById.put(s.getId(), s);
        return state;
    }

    private List<String> groupCols(PipelineConfigDTO config) {
        if (config.getGroupByCols() != null && !config.getGroupByCols().isEmpty()) return config.getGroupByCols();
        if (config.getGroupCols() != null) return config.getGroupCols();
        return Collections.emptyList();
    }

    private void processDto(ProcessState state, DocumentDTO dto) {
        applySourceFromExtraFields(dto);
        String sourceKey = sourceKey(dto);
        dto.setSourceKey(sourceKey);
        if (statusFiltered(state, dto)) return;
        boolean finalFlag = applyWorkflowFlags(state.config, dto);
        if (skipBatchDuplicate(state, dto, sourceKey)) return;
        state.seenSourceKeysInBatch.add(sourceKey);
        Document existing = state.existingBySourceKey.get(sourceKey);
        if (existing != null) handleExisting(state, existing, dto, finalFlag);
        else handleNew(state, dto, finalFlag);
    }

    private void applySourceFromExtraFields(DocumentDTO dto) {
        if (dto.getExtraFields() != null && dto.getExtraFields().containsKey("source")) {
            dto.setSource(dto.getExtraFields().get("source"));
        }
    }

    private String sourceKey(DocumentDTO dto) {
        String sourceKey = DeduplicationIndex.normalize(dto.getSourceKey());
        return sourceKey != null ? sourceKey : Document.fingerprint(dto.getGroupKey(), dto.getAmount(), dto.getDate());
    }

    private boolean statusFiltered(ProcessState state, DocumentDTO dto) {
        if (!state.hasStatusFilter) return false;
        String sourceStatus = dto.getSourceStatus();
        if (sourceStatus != null && state.allowedStatuses.contains(sourceStatus)) return false;
        state.statusSkipped++;
        state.auditBatch.add(runLogFactory.buildDetailedLog(state.runId, state.tenantId, dto,
                PipelineRunLogStatus.SKIPPED, "STATUS_FILTER", "Status filter: value='" + sourceStatus + "' not in allowed list"));
        return true;
    }

    private boolean applyWorkflowFlags(PipelineConfigDTO config, DocumentDTO dto) {
        String sourceStatus = dto.getSourceStatus();
        boolean finalFlag = true;
        if (sourceStatus != null && config.getProvisionalStatuses() != null && config.getProvisionalStatuses().contains(sourceStatus)) {
            finalFlag = false;
            if (dto.getReceivedDate() == null) dto.setReceivedDate(Instant.now());
        } else if (sourceStatus != null && config.getFinalStatuses() != null
                && config.getFinalStatuses().contains(sourceStatus) && dto.getValidationDate() == null) {
            dto.setValidationDate(Instant.now());
        }
        dto.setIsFinal(finalFlag);
        if (dto.getSource() == null) dto.setSource(sourceStatus != null ? sourceStatus : "WORKFLOW_IMPORT");
        return finalFlag;
    }

    private boolean skipBatchDuplicate(ProcessState state, DocumentDTO dto, String sourceKey) {
        if (!state.seenSourceKeysInBatch.contains(sourceKey)) return false;
        state.dedupSkipped++;
        state.auditBatch.add(runLogFactory.buildDetailedLog(state.runId, state.tenantId, dto,
                PipelineRunLogStatus.SKIPPED, "IMPORT_DUPLICATE", "Duplicate source_key in current batch"));
        return true;
    }

    private void handleExisting(ProcessState state, Document existing, DocumentDTO dto, boolean finalFlag) {
        if (hasStoredDifference(existing, dto, finalFlag)) {
            reconcileExisting(state, existing, dto, finalFlag);
        } else {
            state.dedupSkipped++;
            state.auditBatch.add(runLogFactory.buildDetailedLog(state.runId, state.tenantId, dto,
                    PipelineRunLogStatus.SKIPPED, "IMPORT_DUPLICATE", "Document source_key already exists"));
        }
    }

    private void reconcileExisting(ProcessState state, Document existing, DocumentDTO dto, boolean finalFlag) {
        documentFactory.applyDto(existing, dto);
        existing.setFinal(finalFlag);
        existing.setIgnored(false);
        existing.setIgnoreReason(null);
        existing.setRecordType(state.recordType);
        state.documentsToSave.add(existing);
        updateValidatedDate(existing, state.seriesById, state.seriesToSave);
        state.auditBatch.add(runLogFactory.buildDetailedLog(state.runId, state.tenantId, dto,
                PipelineRunLogStatus.SUCCESS, "SOURCE_RECONCILE", "Updated existing Document by source_key"));
    }

    private void handleNew(ProcessState state, DocumentDTO dto, boolean finalFlag) {
        Optional<Series> seriesOpt = seriesResolver.resolveSeriesInMemory(
                state.allSeries, dto.getGroupKey(), dto.getGroupLabel(), dto.getExtraFields(), state.groupCols);
        if (seriesOpt.isPresent()) state.toScore.add(new DocumentScorer.ScoringContext(dto, seriesOpt.get(), false));
        else startLearningSeries(state, dto, finalFlag);
    }

    private void startLearningSeries(ProcessState state, DocumentDTO dto, boolean finalFlag) {
        Series learningSeries = seriesResolver.createLearningSeries(state.pipeline, state.tenantId, dto, state.groupCols, state.config);
        state.allSeries.add(learningSeries);
        state.seriesById.put(learningSeries.getId(), learningSeries);
        Document learningEntity = documentFactory.buildDocumentEntity(
                dto, state.pipeline, state.tenantId, "import", DocumentStatus.ACTIVE, null, finalFlag);
        learningEntity.setSeriesId(learningSeries.getId());
        state.documentsToSave.add(learningEntity);
        state.imported++;
        state.auditBatch.add(runLogFactory.buildDetailedLog(state.runId, state.tenantId, dto,
                PipelineRunLogStatus.SUCCESS, "IMPORTED", "Started a learning series - collecting, not scored yet"));
    }

    private boolean hasStoredDifference(Document existing, DocumentDTO dto, boolean finalFlag) {
        return !Objects.equals(existing.getGroupKey(), dto.getGroupKey())
                || !Objects.equals(existing.getGroupLabel(), dto.getGroupLabel())
                || !Objects.equals(existing.getBudgetAxisKey(), dto.getBudgetAxisKey())
                || !Objects.equals(existing.getAmount(), dto.getAmount())
                || !Objects.equals(existing.getDate(), dto.getDate())
                || !Objects.equals(existing.getSourceStatus(), dto.getSourceStatus())
                || existing.isFinal() != finalFlag;
    }

    private void updateValidatedDate(Document document, Map<UUID, Series> seriesById, Map<UUID, Series> seriesToSave) {
        if (!document.isFinal() || document.getSeriesId() == null || document.getDate() == null) return;
        Series series = seriesById.get(document.getSeriesId());
        if (series == null) return;
        LocalDate documentDate = document.getDate();
        if (series.getLastValidatedDate() == null || documentDate.isAfter(series.getLastValidatedDate())) {
            series.setLastValidatedDate(documentDate);
            seriesToSave.put(series.getId(), series);
            log.info("Series {} lastValidatedDate updated to {} via source_key reconciliation",
                    series.getId(), documentDate);
        }
    }

    public record Result(int imported,
                         int dedupSkipped,
                         int statusSkipped,
                         List<DocumentScorer.ScoringContext> toScore,
                         List<Document> documentsToSave,
                         Map<UUID, Series> seriesToSave) {}
}
