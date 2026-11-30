package com.anomaly.detection.engine.executor;

import com.anomaly.detection.document.dto.DocumentDTO;
import com.anomaly.detection.pipeline.dto.PipelineRunError;
import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import com.anomaly.detection.document.entity.Document;
import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.pipeline.entity.PipelineRun;
import com.anomaly.detection.pipeline.entity.PipelineRunLog;
import com.anomaly.detection.series.entity.Series;
import com.anomaly.detection.pipeline.enums.PipelineRunLogStatus;
import com.anomaly.detection.pipeline.enums.PipelineRunStatus;
import com.anomaly.detection.document.enums.RecordType;
import com.anomaly.detection.common.exception.PipelineExecutionException;
import com.anomaly.detection.engine.adapter.AdapterContext;
import com.anomaly.detection.engine.adapter.DataSourceAdapter;
import com.anomaly.detection.engine.normalizer.DocumentNormalizer;
import com.anomaly.detection.engine.normalizer.NormalizationResult;
import com.anomaly.detection.engine.run.DocumentScorer;
import com.anomaly.detection.engine.run.GroupQualifier;
import com.anomaly.detection.engine.run.ImportCursorResolver;
import com.anomaly.detection.engine.run.MissingScanner;
import com.anomaly.detection.engine.run.ProvisionalReconciler;
import com.anomaly.detection.engine.run.RunContext;
import com.anomaly.detection.engine.run.RunDocumentProcessor;
import com.anomaly.detection.engine.run.RunFinalizer;
import com.anomaly.detection.engine.run.RunLogFactory;
import com.anomaly.detection.engine.run.VolumeScanner;
import com.anomaly.detection.document.repository.DocumentRepository;
import com.anomaly.detection.pipeline.repository.PipelineRunLogRepository;
import com.anomaly.detection.pipeline.repository.PipelineRunRepository;
import com.anomaly.detection.pipeline.repository.PipelineRepository;
import com.anomaly.detection.series.service.SeriesService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class GenericPipelineRunExecutor {

    private static final Logger log = LoggerFactory.getLogger(GenericPipelineRunExecutor.class);

    private final AdapterContext adapterContext;
    private final DocumentNormalizer normalizer;
    private final SeriesService seriesService;
    private final DocumentRepository documentRepository;
    private final PipelineRunRepository pipelineRunRepository;
    private final PipelineRepository pipelineRepository;
    private final PipelineRunLogRepository pipelineRunLogRepository;
    private final ObjectMapper objectMapper;
    private final RunLogFactory runLogFactory;
    private final GroupQualifier groupQualifier;
    private final ImportCursorResolver importCursorResolver;
    private final DocumentScorer documentScorer;
    private final MissingScanner missingScanner;
    private final VolumeScanner volumeScanner;
    private final RunFinalizer runFinalizer;
    private final RunDocumentProcessor runDocumentProcessor;
    private final ProvisionalReconciler provisionalReconciler;

    public GenericPipelineRunExecutor(AdapterContext adapterContext,
                                      DocumentNormalizer normalizer,
                                      SeriesService seriesService,
                                       DocumentRepository documentRepository,
                                       PipelineRunRepository pipelineRunRepository,
                                       PipelineRepository pipelineRepository,
                                       PipelineRunLogRepository pipelineRunLogRepository,
                                      ObjectMapper objectMapper,
                                      RunLogFactory runLogFactory,
                                      GroupQualifier groupQualifier,
                                      ImportCursorResolver importCursorResolver,
                                      DocumentScorer documentScorer,
                                      MissingScanner missingScanner,
                                      VolumeScanner volumeScanner,
                                      RunFinalizer runFinalizer,
                                      RunDocumentProcessor runDocumentProcessor,
                                      ProvisionalReconciler provisionalReconciler) {
        this.adapterContext = adapterContext;
        this.normalizer = normalizer;
        this.seriesService = seriesService;
        this.documentRepository = documentRepository;
        this.pipelineRunRepository = pipelineRunRepository;
        this.pipelineRepository = pipelineRepository;
        this.pipelineRunLogRepository = pipelineRunLogRepository;
        this.objectMapper = objectMapper;
        this.runLogFactory = runLogFactory;
        this.groupQualifier = groupQualifier;
        this.importCursorResolver = importCursorResolver;
        this.documentScorer = documentScorer;
        this.missingScanner = missingScanner;
        this.volumeScanner = volumeScanner;
        this.runFinalizer = runFinalizer;
        this.runDocumentProcessor = runDocumentProcessor;
        this.provisionalReconciler = provisionalReconciler;
    }

    public PipelineRun execute(Pipeline pipeline, UUID tenantId, PipelineRun run,
                               PipelineConfigDTO config, Instant startedAt) {
        RunContext runContext = new RunContext(pipeline, tenantId, run, startedAt);
        List<PipelineRunLog> auditBatch = runContext.auditBatch;
        RecordType recordType = resolveRecordType(config);

        ProvisionalReconciler.Result reconcile =
                provisionalReconciler.reconcile(pipeline, tenantId, config, run.getId(), auditBatch);

        ImportCursorResolver.Result cursor = importCursorResolver.resolve(pipeline, tenantId, config);
        boolean incrementalCursor = cursor.incrementalCursor();
        var sinceDate = cursor.sinceDate();

        DataSourceAdapter adapter = adapterContext.getAdapter(pipeline.getSourceType());
        List<Map<String, String>> rawRows = adapter.fetch(pipeline, config, sinceDate);
        log.info("Fetched {} raw rows (since {}, key>{}) from source for pipeline {} (+{} provisional reconciled, {} removed)",
                rawRows.size(), sinceDate, incrementalCursor ? pipeline.getLastCursorKey() : "-", pipeline.getId(),
                reconcile.refresh().size(), reconcile.removed());
        if (!rawRows.isEmpty()) {
            log.info("First raw row keys for pipeline {}: {}", pipeline.getId(), rawRows.get(0).keySet());
        }

        NormalizationResult normalizationResult = normalizer.normalizeAll(rawRows, config);
        List<DocumentDTO> documentDTOs = normalizationResult.getValidDocuments();
        log.info("Normalization complete: {} valid, {} skipped",
                documentDTOs.size(), normalizationResult.getSkippedRows().size());
        recordNormalizationFailures(run, tenantId, normalizationResult, auditBatch);

        if (!reconcile.refresh().isEmpty()) {
            documentDTOs.addAll(reconcile.refresh());
        }

        if (rawRows.isEmpty() && documentDTOs.isEmpty()) {
            finishReconcileOnly(pipeline, run, auditBatch, reconcile.removed());
            return run;
        }

        if (documentDTOs.isEmpty()) {
            failEmptyNormalization(run, rawRows.size(), normalizationResult, auditBatch);
        }

        GroupQualifier.Result groupQualification = groupQualifier.qualify(documentDTOs, run.getId(), tenantId, auditBatch);
        int singleDocumentDropped = groupQualification.singleDocumentDropped();
        int inactiveGroupDropped = groupQualification.inactiveGroupDropped();
        documentDTOs = groupQualification.qualifiedDocuments();

        int anomalies = 0;
        int alerts = 0;
        int totalSkipped = normalizationResult.getSkippedRows().size();

        RunDocumentProcessor.Result processed = runDocumentProcessor.process(documentDTOs, pipeline, tenantId,
                run.getId(), config, recordType, auditBatch);
        int imported = processed.imported();
        int dedupSkipped = processed.dedupSkipped();
        int statusSkipped = processed.statusSkipped();
        List<DocumentScorer.ScoringContext> toScore = processed.toScore();
        List<Document> documentsToSave = processed.documentsToSave();
        Map<UUID, Series> seriesToSave = processed.seriesToSave();

        DocumentScorer.ScoreRequest scoreRequest = new DocumentScorer.ScoreRequest()
                .toScore(toScore)
                .pipeline(pipeline)
                .tenantId(tenantId)
                .config(config)
                .runId(run.getId())
                .recordType(recordType)
                .seriesToSave(seriesToSave)
                .auditBatch(auditBatch);
        DocumentScorer.Result scoringResult = documentScorer.score(scoreRequest);
        imported += scoringResult.imported();
        anomalies += scoringResult.anomalies();
        alerts += scoringResult.alerts();

        if (!documentsToSave.isEmpty()) {
            documentsToSave.forEach(document -> document.setRecordType(recordType));
            documentRepository.saveAll(documentsToSave);
            log.info("Batch saved {} documents", documentsToSave.size());
        }
        if (!seriesToSave.isEmpty()) {
            seriesService.saveAll(seriesToSave.values());
            log.info("Saved {} updated series", seriesToSave.size());
        }

        if (checkEnabled(config, "MISSING")) {
            MissingScanner.Result missingResult = missingScanner.scan(pipeline, tenantId);
            anomalies += missingResult.anomalies();
            alerts += missingResult.alerts();
        }

        if (checkEnabled(config, "VOLUME") || checkEnabled(config, "TOO_MANY")) {
            VolumeScanner.Result volumeResult = volumeScanner.scan(pipeline, tenantId);
            anomalies += volumeResult.anomalies();
            alerts += volumeResult.alerts();
        }

        int qualificationDropped = singleDocumentDropped + inactiveGroupDropped;
        RunFinalizer.SuccessContext successContext = new RunFinalizer.SuccessContext()
                .pipeline(pipeline)
                .run(run)
                .auditBatch(auditBatch)
                .incrementalCursor(incrementalCursor)
                .rawRows(rawRows)
                .config(config)
                .imported(imported)
                .totalSkipped(totalSkipped)
                .qualificationDropped(qualificationDropped)
                .dedupSkipped(dedupSkipped)
                .statusSkipped(statusSkipped)
                .anomalies(anomalies)
                .alerts(alerts);
        runFinalizer.finishSuccess(successContext);
        return run;
    }

    private void recordNormalizationFailures(PipelineRun run, UUID tenantId, NormalizationResult normalizationResult,
                                             List<PipelineRunLog> auditBatch) {
        for (NormalizationResult.SkippedRow skippedRow : normalizationResult.getSkippedRows()) {
            String rawDataStr;
            try {
                rawDataStr = objectMapper.writeValueAsString(skippedRow.getRawData());
            } catch (Exception _) {
                rawDataStr = String.valueOf(skippedRow.getRawData());
            }
            PipelineRunError err = new PipelineRunError(skippedRow.getLineNumber(), rawDataStr, skippedRow.getReason());
            String errJson = "";
            try {
                errJson = objectMapper.writeValueAsString(List.of(err));
            } catch (Exception ex) {
                log.error("Failed to serialize PipelineRunError", ex);
            }
            PipelineRunLog runLog = runLogFactory.buildLog(run.getId(), tenantId, skippedRow.getRawData(),
                    PipelineRunLogStatus.FAILED, "Normalization: " + skippedRow.getReason());
            runLog.setCategory("NORMALIZATION");
            runLog.setErrorsJson(errJson);
            auditBatch.add(runLog);
        }
    }

    private void finishReconcileOnly(Pipeline pipeline, PipelineRun run, List<PipelineRunLog> auditBatch, int removed) {
        if (!auditBatch.isEmpty()) pipelineRunLogRepository.saveAll(auditBatch);
        pipeline.setLastRunAt(Instant.now());
        pipelineRepository.save(pipeline);
        run.setStatus(removed > 0 ? PipelineRunStatus.SUCCESS : PipelineRunStatus.EMPTY);
        run.setFinishedAt(Instant.now());
        run.setDocumentsImported(0);
        pipelineRunRepository.save(run);
        log.info("Pipeline run {} — no source rows; {} provisional document(s) removed by reconcile",
                run.getStatus(), removed);
    }

    private void failEmptyNormalization(PipelineRun run, int rawRowCount, NormalizationResult normalizationResult,
                                        List<PipelineRunLog> auditBatch) {
        if (!auditBatch.isEmpty()) pipelineRunLogRepository.saveAll(auditBatch);
        String firstReason = normalizationResult.getSkippedRows().isEmpty() ? ""
                : " (1ʳᵉ cause : " + normalizationResult.getSkippedRows().get(0).getReason() + ")";
        String msg = rawRowCount + " lignes lues mais 0 valides après normalisation — vérifiez les mappages de colonnes" + firstReason;
        run.setStatus(PipelineRunStatus.FAILED);
        run.setErrorMessage(msg);
        run.setDocumentsImported(0);
        run.setDocumentsSkipped(normalizationResult.getSkippedRows().size());
        run.setFinishedAt(Instant.now());
        pipelineRunRepository.save(run);
        throw new PipelineExecutionException(msg);
    }

    private boolean checkEnabled(PipelineConfigDTO config, String check) {
        List<String> enabled = config != null ? config.getEnabledChecks() : null;
        return enabled == null || enabled.isEmpty() || enabled.contains(check);
    }

    private RecordType resolveRecordType(PipelineConfigDTO config) {

        if (config == null || config.getRecordType() == null || config.getRecordType().isBlank()) {
            return RecordType.INVOICE;
        }
        try {
            return RecordType.valueOf(config.getRecordType().trim().toUpperCase());
        } catch (IllegalArgumentException _) {
            throw new IllegalArgumentException("Type de document inconnu : '" + config.getRecordType()
                    + "'. Types acceptés : " + java.util.Arrays.toString(RecordType.values()));
        }
    }
}
