package com.anomaly.detection.engine.run;

import com.anomaly.detection.document.dto.DocumentDTO;
import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import com.anomaly.detection.engine.python.DetectRequest;
import com.anomaly.detection.engine.python.DetectResponse;
import com.anomaly.detection.series.entity.Anomaly;
import com.anomaly.detection.document.entity.Document;
import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.pipeline.entity.PipelineRunLog;
import com.anomaly.detection.series.entity.Series;
import com.anomaly.detection.document.enums.DocumentStatus;
import com.anomaly.detection.pipeline.enums.PipelineRunLogStatus;
import com.anomaly.detection.document.enums.RecordType;
import com.anomaly.detection.series.enums.SeriesState;
import com.anomaly.detection.series.mapper.AnomalyMapper;
import com.anomaly.detection.document.repository.DocumentRepository;
import com.anomaly.detection.series.repository.AnomalyRepository;
import com.anomaly.detection.alert.service.AlertService;
import com.anomaly.detection.series.service.DetectionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class DocumentScorer {

    private static final Logger log = LoggerFactory.getLogger(DocumentScorer.class);

    private final DetectionService detectionService;
    private final AlertService alertService;
    private final DocumentRepository documentRepository;
    private final AnomalyRepository anomalyRepository;
    private final AnomalyMapper anomalyMapper;
    private final DocumentFactory documentFactory;
    private final RunLogFactory runLogFactory;

    private static final class ScoreBatch {
        final List<Document> scoredDocuments = new ArrayList<>();
        final List<AnomalyCandidate> candidates = new ArrayList<>();
        int imported;
        int anomalies;
    }

    public DocumentScorer(DetectionService detectionService,
                         AlertService alertService,
                         DocumentRepository documentRepository,
                         AnomalyRepository anomalyRepository,
                         AnomalyMapper anomalyMapper,
                         DocumentFactory documentFactory,
                         RunLogFactory runLogFactory) {
        this.detectionService = detectionService;
        this.alertService = alertService;
        this.documentRepository = documentRepository;
        this.anomalyRepository = anomalyRepository;
        this.anomalyMapper = anomalyMapper;
        this.documentFactory = documentFactory;
        this.runLogFactory = runLogFactory;
    }

    public Result score(ScoreRequest request) {
        List<ScoringContext> toScore = request.toScore;
        if (toScore.isEmpty()) {
            return new Result(0, 0, 0);
        }

        log.info("Batch scoring {} documents via Python...", toScore.size());
        List<DetectResponse> responses = detectionService.scoreBatch(buildRequests(toScore));
        ScoreBatch batch = new ScoreBatch();

        for (int i = 0; i < toScore.size(); i++) {
            applyScore(request, batch, toScore.get(i), responses.get(i));
        }

        saveScoredDocuments(batch.scoredDocuments, request.recordType);
        saveAnomalies(batch.candidates, request.tenantId);
        int alerts = createAlerts(batch.candidates, request.tenantId, request.pipeline.getId());
        return new Result(batch.imported, batch.anomalies, alerts);
    }

    private List<DetectRequest> buildRequests(List<ScoringContext> toScore) {
        List<DetectRequest> requests = new ArrayList<>();
        for (ScoringContext ctx : toScore) {
            requests.add(detectionService.buildRequest(ctx.dto, ctx.series));
        }
        return requests;
    }

    private void applyScore(ScoreRequest request, ScoreBatch batch, ScoringContext ctx, DetectResponse response) {
        boolean flagged = isFlagged(request.config, ctx, response);
        DocumentStatus status = flagged ? DocumentStatus.ANOMALY : DocumentStatus.ACTIVE;
        Document scored = documentFactory.buildDocumentEntity(ctx.dto, request.pipeline, request.tenantId,
                "import", status, null, !Boolean.FALSE.equals(ctx.dto.getIsFinal()));
        scored.setSeriesId(ctx.series.getId());
        batch.scoredDocuments.add(scored);
        batch.imported++;
        updateSeriesDates(request, ctx);
        if (flagged) {
            batch.anomalies++;
            batch.candidates.add(new AnomalyCandidate(scored, response, ctx.series, ctx.dto.getAmount()));
        }
        request.auditBatch.add(runLogFactory.buildDetailedLog(request.runId, request.tenantId, ctx.dto,
                PipelineRunLogStatus.SUCCESS, "IMPORTED", "Imported as " + status + " (score=" + String.format("%.1f", response.getScore()) + ")"));
    }

    private boolean isFlagged(PipelineConfigDTO config, ScoringContext ctx, DetectResponse response) {
        boolean isHistorical = ctx.series.getLastDate() != null && ctx.dto.getDate() != null
                && ctx.dto.getDate().isBefore(ctx.series.getLastDate());
        boolean seriesReady = ctx.series.getState() == SeriesState.READY;
        return response.getScore() > 0 && !isHistorical && seriesReady && checkEnabled(config, "AMOUNT");
    }

    private void updateSeriesDates(ScoreRequest request, ScoringContext ctx) {
        if (ctx.dto.getDate() == null) return;
        boolean seriesUpdated = updateLatestDate(ctx);
        if (updateLastReceivedDate(ctx)) seriesUpdated = true;
        if (updateLastValidatedDate(ctx)) seriesUpdated = true;
        if (seriesUpdated) request.seriesToSave.put(ctx.series.getId(), ctx.series);
    }

    private boolean updateLatestDate(ScoringContext ctx) {
        if (ctx.series.getLastDate() != null && !ctx.dto.getDate().isAfter(ctx.series.getLastDate())) return false;
        ctx.series.setLastDate(ctx.dto.getDate());
        return true;
    }

    private boolean updateLastReceivedDate(ScoringContext ctx) {
        if (ctx.series.getLastReceivedDate() != null && !ctx.dto.getDate().isAfter(ctx.series.getLastReceivedDate())) return false;
        ctx.series.setLastReceivedDate(ctx.dto.getDate());
        return true;
    }

    private boolean updateLastValidatedDate(ScoringContext ctx) {
        if (Boolean.FALSE.equals(ctx.dto.getIsFinal())) return false;
        if (ctx.series.getLastValidatedDate() != null && !ctx.dto.getDate().isAfter(ctx.series.getLastValidatedDate())) return false;
        ctx.series.setLastValidatedDate(ctx.dto.getDate());
        return true;
    }

    private void saveScoredDocuments(List<Document> scoredDocuments, RecordType recordType) {
        if (scoredDocuments.isEmpty()) return;
        scoredDocuments.forEach(document -> document.setRecordType(recordType));
        documentRepository.saveAll(scoredDocuments);
    }

    private void saveAnomalies(List<AnomalyCandidate> candidates, UUID tenantId) {
        List<Anomaly> anomaliesToSave = new ArrayList<>();
        for (AnomalyCandidate c : candidates) {
            Anomaly anomaly = anomalyMapper.toEntity(c.response);
            anomaly.setTenantId(tenantId);
            anomaly.setDocumentId(c.document.getId());
            anomaly.setSeriesId(c.series.getId());
            anomaliesToSave.add(anomaly);
            c.anomaly = anomaly;
        }
        if (!anomaliesToSave.isEmpty()) anomalyRepository.saveAll(anomaliesToSave);
    }

    private int createAlerts(List<AnomalyCandidate> candidates, UUID tenantId, UUID pipelineId) {
        if (candidates.isEmpty()) return 0;
        // Batch: one transaction + one dedup query + one saveAll for the whole run, instead of a
        // transaction and several queries per anomaly (the bottleneck on large, anomaly-heavy imports).
        List<AlertService.AlertCandidate> batch = new ArrayList<>(candidates.size());
        for (AnomalyCandidate c : candidates) {
            batch.add(new AlertService.AlertCandidate(c.anomaly, c.document, c.amount));
        }
        return alertService.createBatch(batch, tenantId, pipelineId);
    }

    private boolean checkEnabled(PipelineConfigDTO config, String check) {
        List<String> enabled = config != null ? config.getEnabledChecks() : null;
        return enabled == null || enabled.isEmpty() || enabled.contains(check);
    }

    public record Result(int imported, int anomalies, int alerts) {}

    public static final class ScoreRequest {
        private List<ScoringContext> toScore;
        private Pipeline pipeline;
        private UUID tenantId;
        private PipelineConfigDTO config;
        private UUID runId;
        private RecordType recordType;
        private Map<UUID, Series> seriesToSave;
        private List<PipelineRunLog> auditBatch;

        public ScoreRequest toScore(List<ScoringContext> toScore) { this.toScore = toScore; return this; }
        public ScoreRequest pipeline(Pipeline pipeline) { this.pipeline = pipeline; return this; }
        public ScoreRequest tenantId(UUID tenantId) { this.tenantId = tenantId; return this; }
        public ScoreRequest config(PipelineConfigDTO config) { this.config = config; return this; }
        public ScoreRequest runId(UUID runId) { this.runId = runId; return this; }
        public ScoreRequest recordType(RecordType recordType) { this.recordType = recordType; return this; }
        public ScoreRequest seriesToSave(Map<UUID, Series> seriesToSave) { this.seriesToSave = seriesToSave; return this; }
        public ScoreRequest auditBatch(List<PipelineRunLog> auditBatch) { this.auditBatch = auditBatch; return this; }
    }

    public static class ScoringContext {
        public final DocumentDTO dto;
        public final Series series;
        public final boolean isDuplicate;

        public ScoringContext(DocumentDTO dto, Series series, boolean isDuplicate) {
            this.dto = dto;
            this.series = series;
            this.isDuplicate = isDuplicate;
        }
    }

    private static class AnomalyCandidate {
        final Document document;
        final DetectResponse response;
        final Series series;
        final double amount;
        Anomaly anomaly;
        AnomalyCandidate(Document document, DetectResponse response, Series series, double amount) {
            this.document = document; this.response = response; this.series = series; this.amount = amount;
        }
    }
}
