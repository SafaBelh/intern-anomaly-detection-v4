package com.anomaly.detection.engine.run;

import com.anomaly.detection.document.dto.DocumentDTO;
import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import com.anomaly.detection.engine.python.DetectRequest;
import com.anomaly.detection.engine.python.DetectResponse;
import com.anomaly.detection.series.entity.Anomaly;
import com.anomaly.detection.document.entity.Document;
import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.series.entity.Series;
import com.anomaly.detection.document.enums.DocumentStatus;
import com.anomaly.detection.series.enums.SeriesState;
import com.anomaly.detection.series.mapper.AnomalyMapper;
import com.anomaly.detection.document.mapper.DocumentMapper;
import com.anomaly.detection.engine.checks.RhythmCheck;
import com.anomaly.detection.series.repository.AnomalyRepository;
import com.anomaly.detection.series.repository.SeriesRepository;
import com.anomaly.detection.document.repository.DocumentRepository;
import com.anomaly.detection.alert.service.AlertService;
import com.anomaly.detection.series.service.DetectionService;
import com.anomaly.detection.series.service.SeriesService;
import tools.jackson.databind.ObjectMapper;
import lombok.Getter;
import lombok.Setter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

import static com.anomaly.detection.common.util.NumberUtil.round2;

@Component
public class PostImportRescorer {

    private static final Logger log = LoggerFactory.getLogger(PostImportRescorer.class);

    private final SeriesService seriesService;
    private final DocumentRepository documentRepository;
    private final DetectionService detectionService;
    private final DocumentMapper documentMapper;
    private final AnomalyMapper anomalyMapper;
    private final AnomalyRepository anomalyRepository;
    private final AlertService alertService;
    private final SeriesResolver seriesResolver;
    private final SeriesRepository seriesRepository;
    private final RhythmCheck rhythmCheck;
    private final ObjectMapper objectMapper;

    private static class RescoreBatch {
        final List<Document> matched = new ArrayList<>();
        final List<Series> matchedSeries = new ArrayList<>();
        final List<DetectRequest> requests = new ArrayList<>();
        int unresolved;
        int noiseSeen;
        int activeSeen;
        int unmatchedSeen;
        int unresolvedNoise;
    }

    private record ScoringResult(List<Document> toSave, List<AnomalyCandidate> candidates, int found) {}

    public PostImportRescorer(SeriesService seriesService,
                               DocumentRepository documentRepository,
                               DetectionService detectionService,
                               DocumentMapper documentMapper,
                               AnomalyMapper anomalyMapper,
                               AnomalyRepository anomalyRepository,
                               AlertService alertService,
                               SeriesResolver seriesResolver,
                               SeriesRepository seriesRepository,
                               RhythmCheck rhythmCheck,
                               ObjectMapper objectMapper) {
        this.seriesService = seriesService;
        this.documentRepository = documentRepository;
        this.detectionService = detectionService;
        this.documentMapper = documentMapper;
        this.anomalyMapper = anomalyMapper;
        this.anomalyRepository = anomalyRepository;
        this.alertService = alertService;
        this.seriesResolver = seriesResolver;
        this.seriesRepository = seriesRepository;
        this.rhythmCheck = rhythmCheck;
        this.objectMapper = objectMapper;
    }

    @Getter
    @Setter
    public static class RescoreResult {
        private int matched;
        private int anomalies;
        private int alerts;
        private int stillUnmatched;
    }

    @org.springframework.transaction.annotation.Transactional
    public RescoreResult rescoreUnmatched(Pipeline pipeline, UUID tenantId, PipelineConfigDTO config) {
        RescoreResult result = new RescoreResult();
        List<Series> allSeries = seriesService.getAllEntitiesForPipeline(pipeline.getId(), tenantId);
        if (allSeries.isEmpty()) return result;
        Map<UUID, Series> seriesById = seriesById(allSeries);

        List<Document> imported = documentRepository.findAllByTenantIdAndPipelineId(tenantId, pipeline.getId());
        List<String> groupCols = groupCols(config);
        RescoreBatch batch = collectRescoreBatch(imported, allSeries, seriesById, groupCols, tenantId);

        log.info("Rescore candidates for pipeline {}: noise={} active={} unmatched={} → matched={} (unresolvedNoise={}, groupCols={})",
                pipeline.getId(), batch.noiseSeen, batch.activeSeen, batch.unmatchedSeen, batch.matched.size(), batch.unresolvedNoise, groupCols);
        result.setStillUnmatched(batch.unresolved);
        if (batch.requests.isEmpty()) return result;

        ScoringResult scoring = applyResponses(batch, detectionService.scoreBatch(batch.requests), config);
        documentRepository.saveAll(scoring.toSave());
        saveAnomalies(scoring.candidates(), tenantId);
        int alertsRaised = createAlerts(scoring.candidates(), tenantId, pipeline.getId());
        result.setMatched(batch.matched.size());
        result.setAnomalies(scoring.found());
        result.setAlerts(alertsRaised);
        log.info("Rescore for pipeline {}: {} matched, {} anomalies flagged, {} alerts, {} still unmatched",
                pipeline.getId(), batch.matched.size(), scoring.found(), alertsRaised, result.getStillUnmatched());
        return result;
    }

    private Map<UUID, Series> seriesById(List<Series> allSeries) {
        Map<UUID, Series> seriesById = new HashMap<>();
        for (Series s : allSeries) seriesById.put(s.getId(), s);
        return seriesById;
    }

    private List<String> groupCols(PipelineConfigDTO config) {
        if (config != null && config.getGroupByCols() != null && !config.getGroupByCols().isEmpty()) return config.getGroupByCols();
        if (config != null && config.getGroupCols() != null && !config.getGroupCols().isEmpty()) return config.getGroupCols();
        return List.of("group_key", "group_label");
    }

    private RescoreBatch collectRescoreBatch(List<Document> imported, List<Series> allSeries,
            Map<UUID, Series> seriesById, List<String> groupCols, UUID tenantId) {
        RescoreBatch batch = new RescoreBatch();
        // Pre-load which of these documents already have an anomaly in ONE (chunked) query instead
        // of an existsByDocumentId round-trip per document — that per-row query was the stall.
        Set<UUID> withAnomaly = documentIdsWithAnomaly(tenantId, imported);
        for (Document inv : imported) {
            collectRescoreCandidate(batch, inv, allSeries, seriesById, groupCols, withAnomaly);
        }
        return batch;
    }

    private Set<UUID> documentIdsWithAnomaly(UUID tenantId, List<Document> imported) {
        List<UUID> ids = imported.stream().map(Document::getId).toList();
        Set<UUID> withAnomaly = new HashSet<>();
        final int chunk = 1000;
        for (int i = 0; i < ids.size(); i += chunk) {
            List<UUID> slice = ids.subList(i, Math.min(i + chunk, ids.size()));
            for (Anomaly a : anomalyRepository.findAllByTenantIdAndDocumentIdIn(tenantId, slice)) {
                if (a.getDocumentId() != null) withAnomaly.add(a.getDocumentId());
            }
        }
        return withAnomaly;
    }

    private void collectRescoreCandidate(RescoreBatch batch, Document inv, List<Series> allSeries,
            Map<UUID, Series> seriesById, List<String> groupCols, Set<UUID> withAnomaly) {
        boolean isNoise = inv.getStatus() == DocumentStatus.NOISE;
        if (!isRescoreSupported(inv, isNoise)) return;
        countSeen(batch, inv, isNoise);
        if (withAnomaly.contains(inv.getId())) return;
        DocumentDTO dto = documentMapper.toDTO(inv);
        Series series = resolveSeries(inv, dto, allSeries, seriesById, groupCols);
        if (series == null) {
            countUnresolved(batch, inv, isNoise);
            return;
        }
        batch.matched.add(inv);
        batch.matchedSeries.add(series);
        batch.requests.add(detectionService.buildRequest(dto, series));
    }

    private boolean isRescoreSupported(Document inv, boolean isNoise) {
        boolean supportedStatus = isNoise || inv.getStatus() == DocumentStatus.ACTIVE || inv.getStatus() == DocumentStatus.UNMATCHED;
        return !(inv.isIgnored() && !isNoise) && supportedStatus;
    }

    private void countSeen(RescoreBatch batch, Document inv, boolean isNoise) {
        if (isNoise) batch.noiseSeen++;
        else if (inv.getStatus() == DocumentStatus.ACTIVE) batch.activeSeen++;
        else batch.unmatchedSeen++;
    }

    private Series resolveSeries(Document inv, DocumentDTO dto, List<Series> allSeries,
            Map<UUID, Series> seriesById, List<String> groupCols) {
        Series series = inv.getSeriesId() != null ? seriesById.get(inv.getSeriesId()) : null;
        if (series != null) return series;
        return seriesResolver.resolveSeriesInMemory(allSeries, inv.getGroupKey(), inv.getGroupLabel(), dto.getExtraFields(), groupCols)
                .orElse(null);
    }

    private void countUnresolved(RescoreBatch batch, Document inv, boolean isNoise) {
        if (inv.getStatus() == DocumentStatus.UNMATCHED) batch.unresolved++;
        if (isNoise) batch.unresolvedNoise++;
    }

    private ScoringResult applyResponses(RescoreBatch batch, List<DetectResponse> responses, PipelineConfigDTO config) {
        List<Document> toSave = new ArrayList<>();
        List<AnomalyCandidate> candidates = new ArrayList<>();
        int found = 0;
        for (int i = 0; i < batch.matched.size(); i++) {
            if (applyResponse(batch.matched.get(i), batch.matchedSeries.get(i), responses.get(i), config, candidates)) {
                found++;
            }
            toSave.add(batch.matched.get(i));
        }
        return new ScoringResult(toSave, candidates, found);
    }

    private boolean applyResponse(Document inv, Series series, DetectResponse response, PipelineConfigDTO config,
            List<AnomalyCandidate> candidates) {
        double score = response != null && response.getScore() != null ? response.getScore() : 0.0;
        inv.setSeriesId(series.getId());
        if (score > 0 && series.getState() == SeriesState.READY && checkEnabled(config, "AMOUNT")) {
            inv.setStatus(DocumentStatus.ANOMALY);
            inv.setIgnored(false);
            inv.setIgnoreReason(null);
            candidates.add(new AnomalyCandidate(inv, response, series, inv.getAmount() != null ? inv.getAmount() : 0.0));
            return true;
        }
        if (inv.getStatus() == DocumentStatus.UNMATCHED) {
            inv.setStatus(DocumentStatus.ACTIVE);
        }
        return false;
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
        // Batch (one transaction + one dedup query + one saveAll) — same fix as DocumentScorer.
        List<AlertService.AlertCandidate> batch = new ArrayList<>(candidates.size());
        for (AnomalyCandidate c : candidates) {
            batch.add(new AlertService.AlertCandidate(c.anomaly, c.document, c.amount));
        }
        return alertService.createBatch(batch, tenantId, pipelineId);
    }

    @org.springframework.transaction.annotation.Transactional
    public int refineSeriesPostDetection(Pipeline pipeline, UUID tenantId) {
        List<Series> seriesList = seriesService.getAllEntitiesForPipeline(pipeline.getId(), tenantId);
        if (seriesList.isEmpty()) return 0;
        List<Document> all = documentRepository.findAllByTenantIdAndPipelineId(tenantId, pipeline.getId());
        Map<UUID, List<Document>> bySeries = documentsBySeries(all);
        // One query for the docs that already have an anomaly, so RhythmCheck can dedup in memory
        // instead of a query per rhythm-suspect document.
        Set<UUID> withAnomaly = documentIdsWithAnomaly(tenantId, all);
        Map<UUID, Document> byId = documentsById(all);

        List<Series> seriesToSave = new ArrayList<>();
        List<Anomaly> rhythmAnomalies = collectRhythmAnomalies(seriesList, bySeries, tenantId, withAnomaly, seriesToSave);
        if (!seriesToSave.isEmpty()) seriesRepository.saveAll(seriesToSave);
        saveRhythmAnomalies(pipeline, rhythmAnomalies, byId);
        return rhythmAnomalies.size();
    }

    private Map<UUID, Document> documentsById(List<Document> all) {
        Map<UUID, Document> byId = new HashMap<>();
        for (Document d : all) byId.put(d.getId(), d);
        return byId;
    }

    private List<Anomaly> collectRhythmAnomalies(List<Series> seriesList, Map<UUID, List<Document>> bySeries,
            UUID tenantId, Set<UUID> withAnomaly, List<Series> seriesToSave) {
        List<Anomaly> rhythmAnomalies = new ArrayList<>();
        for (Series s : seriesList) {
            List<Document> invs = bySeries.get(s.getId());
            if (invs == null || invs.isEmpty()) continue;
            if (refreshSeriesStats(s, invs)) seriesToSave.add(s);
            rhythmAnomalies.addAll(rhythmCheck.evaluate(s, invs, tenantId, withAnomaly));
        }
        return rhythmAnomalies;
    }

    private void saveRhythmAnomalies(Pipeline pipeline, List<Anomaly> rhythmAnomalies, Map<UUID, Document> byId) {
        if (!rhythmAnomalies.isEmpty()) {
            anomalyRepository.saveAll(rhythmAnomalies);
            // Batch-save the documents RhythmCheck marked ANOMALY in memory (one saveAll, not per doc).
            List<Document> flagged = new ArrayList<>();
            for (Anomaly a : rhythmAnomalies) {
                Document d = byId.get(a.getDocumentId());
                if (d != null) flagged.add(d);
            }
            if (!flagged.isEmpty()) documentRepository.saveAll(flagged);
            log.info("Rhythm-window extras flagged for pipeline {}: {}", pipeline.getId(), rhythmAnomalies.size());
        }
    }

    private Map<UUID, List<Document>> documentsBySeries(List<Document> all) {
        Map<UUID, List<Document>> bySeries = new HashMap<>();
        for (Document inv : all) {
            if (inv.isIgnored() || inv.getSeriesId() == null) continue;
            bySeries.computeIfAbsent(inv.getSeriesId(), k -> new ArrayList<>()).add(inv);
        }
        return bySeries;
    }

    private boolean refreshSeriesStats(Series series, List<Document> invs) {
        List<Document> clean = invs.stream()
                .filter(i -> i.getStatus() != DocumentStatus.ANOMALY)
                .toList();
        if (clean.size() < 2) return false;
        double mu = clean.stream().mapToDouble(Document::getAmount).average().orElse(0);
        double variance = clean.stream().mapToDouble(i -> (i.getAmount() - mu) * (i.getAmount() - mu)).sum() / (clean.size() - 1);
        double sigma = Math.sqrt(variance);
        series.setMu(round2(mu));
        series.setSigma(round2(sigma));
        series.setCv(mu > 0 ? round2(sigma / mu) : 0.0);
        writeMonthlyMu(series, clean);
        return true;
    }

    private void writeMonthlyMu(Series series, List<Document> clean) {
        Map<Integer, Double> sums = new TreeMap<>();
        Map<Integer, Integer> counts = new TreeMap<>();
        for (Document i : clean) {
            int m = i.getDate().getMonthValue();
            sums.merge(m, i.getAmount(), Double::sum);
            counts.merge(m, 1, Integer::sum);
        }
        Map<Integer, Double> monthlyMu = new TreeMap<>();
        sums.forEach((m, sum) -> monthlyMu.put(m, round2(sum / counts.get(m))));
        try { series.setMonthlyMu(objectMapper.writeValueAsString(monthlyMu)); } catch (Exception _) { /* serialization failed; leave monthlyMu unchanged */ }
    }

    private boolean checkEnabled(PipelineConfigDTO config, String check) {
        List<String> enabled = config != null ? config.getEnabledChecks() : null;
        return enabled == null || enabled.isEmpty() || enabled.contains(check);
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
