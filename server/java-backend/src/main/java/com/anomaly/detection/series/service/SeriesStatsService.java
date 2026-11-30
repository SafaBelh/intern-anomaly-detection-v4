package com.anomaly.detection.series.service;

import com.anomaly.detection.common.exception.PipelineNotFoundException;
import com.anomaly.detection.common.util.JsonUtil;
import com.anomaly.detection.config.TenantContext;
import com.anomaly.detection.document.entity.Document;
import com.anomaly.detection.document.repository.DocumentRepository;
import com.anomaly.detection.engine.adapter.AdapterContext;
import com.anomaly.detection.engine.adapter.DataSourceAdapter;
import com.anomaly.detection.engine.normalizer.DocumentNormalizer;
import com.anomaly.detection.engine.normalizer.NormalizationResult;
import com.anomaly.detection.engine.python.PythonScriptRunner;
import com.anomaly.detection.engine.python.SeriesComputeRequest;
import com.anomaly.detection.engine.python.SeriesComputeResponse;
import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import com.anomaly.detection.pipeline.repository.PipelineRepository;
import com.anomaly.detection.series.entity.Series;
import com.anomaly.detection.series.enums.SeriesState;
import com.anomaly.detection.series.dto.AutoGroupingResultDTO;
import com.anomaly.detection.series.dto.SeriesDTO;
import com.anomaly.detection.series.repository.SeriesRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.anomaly.detection.common.util.NumberUtil.round2;

@Service
public class SeriesStatsService {

    private static final String KEY_GROUP_KEY = "group_key";
    private static final String KEY_GROUP_LABEL = "group_label";
    private static final Logger log = LoggerFactory.getLogger(SeriesStatsService.class);

    private static final class JavaFallbackGroups {
        private final Map<String, List<Document>> groups = new java.util.LinkedHashMap<>();
        private final Map<String, Map<String, String>> groupExtras = new java.util.LinkedHashMap<>();
        private final boolean byLabel;
        private final List<String> extraCols;

        private JavaFallbackGroups(List<String> groupCols) {
            this.byLabel = groupCols != null && groupCols.contains(KEY_GROUP_LABEL);
            this.extraCols = groupCols == null ? List.of()
                    : groupCols.stream().filter(c -> !KEY_GROUP_KEY.equals(c) && !KEY_GROUP_LABEL.equals(c)).toList();
        }
    }

    private record ScenarioStats(List<String> groupCols, List<SeriesDTO> series, double avgCv,
            long flagged, long noise, double score, String label, String decision) {}

    private final PipelineRepository pipelineRepository;
    private final SeriesRepository seriesRepository;
    private final DocumentRepository documentRepository;
    private final AdapterContext adapterContext;
    private final DocumentNormalizer normalizer;
    private final PythonScriptRunner pythonRunner;
    private final ObjectMapper objectMapper;
    private final SeriesGroupingSupport support;

    public SeriesStatsService(PipelineRepository pipelineRepository,
            SeriesRepository seriesRepository,
            DocumentRepository documentRepository,
            AdapterContext adapterContext,
            DocumentNormalizer normalizer,
            PythonScriptRunner pythonRunner,
            ObjectMapper objectMapper,
            SeriesGroupingSupport support) {
        this.pipelineRepository = pipelineRepository;
        this.seriesRepository = seriesRepository;
        this.documentRepository = documentRepository;
        this.adapterContext = adapterContext;
        this.normalizer = normalizer;
        this.pythonRunner = pythonRunner;
        this.objectMapper = objectMapper;
        this.support = support;
    }
    @Transactional(readOnly = true)
    public List<SeriesDTO> buildPreview(UUID pipelineId, List<String> groupCols) {
        UUID tenantId = TenantContext.getTenantId();
        Pipeline pipeline = loadPipeline(pipelineId, tenantId);
        PipelineConfigDTO config = deserializeConfig(pipeline);

        DataSourceAdapter adapter = adapterContext.getAdapter(pipeline.getSourceType());
        List<Map<String, String>> rawRows = adapter.fetch(pipeline, config, null);

        NormalizationResult normResult = normalizer.normalizeAll(rawRows, config);

        SeriesComputeRequest request = support.buildComputeRequest(normResult.getValidDocuments(), groupCols);
        log.info("buildPreview sending request with {} documents",
                request.getDocuments() != null ? request.getDocuments().size() : 0);

        SeriesComputeResponse response = pythonRunner.computeSeries(request);
        log.info("buildPreview Python response series count: {}, content: {}",
                response != null && response.getSeries() != null ? response.getSeries().size() : 0,
                JsonUtil.write(objectMapper, response));

        return support.mapResponseToDTOs(response, groupCols);
    }
    @Transactional(readOnly = true)
    public List<SeriesDTO> buildPreviewFromImported(UUID pipelineId, List<String> groupCols) {
        UUID tenantId = TenantContext.getTenantId();
        loadPipeline(pipelineId, tenantId);
        groupCols = support.normalizeGroupCols(groupCols);
        final List<String> normalizedGroupCols = groupCols;

        List<Document> finalDocuments = documentRepository.findAllByTenantIdAndPipelineIdAndIsFinalTrueAndIgnoredFalse(tenantId, pipelineId);
        List<Document> documents = finalDocuments.isEmpty()
                ? documentRepository.findAllByTenantIdAndPipelineIdAndIgnoredFalse(tenantId, pipelineId)
                : finalDocuments;
        log.info("buildPreviewFromImported: pipeline={} tenant={} → {} documents (finalOnly={})",
                pipelineId, tenantId, documents.size(), !finalDocuments.isEmpty());
        List<SeriesComputeRequest.DocumentRow> rows = documents.stream()
                .map(inv -> {
                    SeriesComputeRequest.DocumentRow row = new SeriesComputeRequest.DocumentRow();
                    row.setId(inv.getId().toString());
                    row.setGroupKey(inv.getGroupKey());
                    row.setGroupLabel(inv.getGroupLabel());
                    Map<String, String> extraData = JsonUtil.read(objectMapper, inv.getExtraData(),
                            new TypeReference<Map<String, String>>() {}, Collections.emptyMap());
                    row.setGroupKeyExtras(support.buildGroupKeyExtrasMap(extraData, normalizedGroupCols));
                    row.setAmount(inv.getAmount());
                    row.setDate(inv.getDate().toString());
                    row.setExtraFields(extraData);
                    return row;
                })
                .toList();
        SeriesComputeRequest request = new SeriesComputeRequest();
        request.setGroupCols(groupCols);
        request.setDocuments(rows);
        log.info("buildPreviewFromImported sending request with {} documents",
                rows != null ? rows.size() : 0);
        SeriesComputeResponse response = pythonRunner.computeSeries(request);
        log.info("buildPreviewFromImported Python response series count: {}, content: {}",
                response != null && response.getSeries() != null ? response.getSeries().size() : 0,
                JsonUtil.write(objectMapper, response));
        List<SeriesDTO> computed = support.mapResponseToDTOs(response, groupCols);
        if (computed.isEmpty() && !rows.isEmpty() && !pythonRunner.isEngineRequired()) {

            computed = computeSeriesJavaFallback(documents, groupCols);
            log.warn("python.engine.required=false — Python returned no series for pipeline {}; Java dev fallback built {}",
                    pipelineId, computed.size());
        }
        return computed;
    }
    private List<SeriesDTO> computeSeriesJavaFallback(List<Document> documents, List<String> groupCols) {
        JavaFallbackGroups fallbackGroups = buildJavaFallbackGroups(documents, groupCols);

        List<SeriesDTO> out = new ArrayList<>();
        for (Map.Entry<String, List<Document>> ge : fallbackGroups.groups.entrySet()) {
            out.add(javaFallbackDto(ge, fallbackGroups));
        }
        return out;
    }

    private JavaFallbackGroups buildJavaFallbackGroups(List<Document> documents, List<String> groupCols) {
        JavaFallbackGroups fallbackGroups = new JavaFallbackGroups(groupCols);
        for (Document inv : documents) {
            addFallbackDocument(fallbackGroups, inv);
        }
        return fallbackGroups;
    }

    private void addFallbackDocument(JavaFallbackGroups fallbackGroups, Document inv) {
        String groupKey = inv.getGroupKey() != null ? inv.getGroupKey() : "";
        if (groupKey.isBlank()) return;
        Map<String, String> extras = fallbackExtras(inv, fallbackGroups.extraCols);
        String key = fallbackKey(inv, groupKey, extras, fallbackGroups.byLabel);
        fallbackGroups.groups.computeIfAbsent(key, x -> new ArrayList<>()).add(inv);
        fallbackGroups.groupExtras.putIfAbsent(key, extras);
    }

    private Map<String, String> fallbackExtras(Document inv, List<String> extraCols) {
        Map<String, String> extras = new java.util.LinkedHashMap<>();
        if (extraCols.isEmpty()) return extras;
        Map<String, String> data = JsonUtil.read(objectMapper, inv.getExtraData(),
                new TypeReference<Map<String, String>>() {}, Collections.emptyMap());
        for (String c : extraCols) {
            extras.put(c, data != null ? data.getOrDefault(c, "") : "");
        }
        return extras;
    }

    private String fallbackKey(Document inv, String groupKey, Map<String, String> extras, boolean byLabel) {
        StringBuilder key = new StringBuilder(groupKey);
        if (byLabel) key.append("||").append(inv.getGroupLabel() != null ? inv.getGroupLabel() : "");
        for (String value : extras.values()) key.append("||").append(value);
        return key.toString();
    }

    private SeriesDTO javaFallbackDto(Map.Entry<String, List<Document>> ge, JavaFallbackGroups fallbackGroups) {
        List<Document> group = ge.getValue();
        group.sort(java.util.Comparator.comparing(Document::getDate));
        int n = group.size();
        double mu = group.stream().mapToDouble(Document::getAmount).average().orElse(0);
        double sigma = sigma(group, mu);
        SeriesDTO dto = new SeriesDTO();
        dto.setGroupKey(group.get(0).getGroupKey());
        dto.setGroupLabel(fallbackGroups.byLabel ? group.get(0).getGroupLabel() : null);
        dto.setN(n);
        dto.setMu(mu);
        dto.setSigma(sigma);
        dto.setCv(mu > 0 ? sigma / mu : 0.0);
        dto.setMedianGapDays(medianGap(group));
        dto.setLastDate(group.get(n - 1).getDate());
        dto.setMonthlyMuMap(monthlyMu(group));
        dto.setUseSeasonality(false);
        dto.setLowVolume(n < 3);
        dto.setFlagged(false);
        Map<String, String> extras = fallbackGroups.groupExtras.get(ge.getKey());
        if (extras != null && !extras.isEmpty()) dto.setGroupKeyExtras(extras);
        dto.setActiveDocumentIds(group.stream().map(Document::getId).toList());
        return dto;
    }

    private double sigma(List<Document> group, double mu) {
        if (group.size() < 2) return 0;
        double variance = group.stream().mapToDouble(i -> (i.getAmount() - mu) * (i.getAmount() - mu)).sum() / (group.size() - 1);
        return Math.sqrt(variance);
    }

    private Integer medianGap(List<Document> group) {
        List<Long> gaps = new ArrayList<>();
        for (int i = 1; i < group.size(); i++) {
            gaps.add(java.time.temporal.ChronoUnit.DAYS.between(group.get(i - 1).getDate(), group.get(i).getDate()));
        }
        gaps.sort(Long::compareTo);
        if (gaps.isEmpty()) return null;
        return gaps.size() % 2 == 1
                ? Math.toIntExact(gaps.get(gaps.size() / 2))
                : (int) ((gaps.get(gaps.size() / 2 - 1) + gaps.get(gaps.size() / 2)) / 2);
    }

    private Map<Integer, Double> monthlyMu(List<Document> group) {
        Map<Integer, Double> monthlySum = new java.util.TreeMap<>();
        Map<Integer, Integer> monthlyCount = new java.util.TreeMap<>();
        for (Document inv : group) {
            int m = inv.getDate().getMonthValue();
            monthlySum.merge(m, inv.getAmount(), Double::sum);
            monthlyCount.merge(m, 1, Integer::sum);
        }
        Map<Integer, Double> monthlyMu = new java.util.TreeMap<>();
        monthlySum.forEach((m, sum) -> monthlyMu.put(m, sum / monthlyCount.get(m)));
        return monthlyMu;
    }
    @Transactional
    public void refreshCommandeSeriesStats(UUID pipelineId, UUID tenantId) {
        List<Series> seriesList = seriesRepository.findAllByTenantIdAndPipelineId(tenantId, pipelineId);
        if (seriesList.isEmpty()) return;
        Map<UUID, List<Document>> bySeries = new HashMap<>();
        for (Document d : documentRepository.findAllByTenantIdAndPipelineIdAndIgnoredFalse(tenantId, pipelineId)) {
            if (d.getSeriesId() == null) continue;
            bySeries.computeIfAbsent(d.getSeriesId(), k -> new ArrayList<>()).add(d);
        }
        for (Series s : seriesList) {
            List<Document> group = bySeries.getOrDefault(s.getId(), List.of());
            double[] amounts = group.stream()
                    .map(Document::getAmount).filter(java.util.Objects::nonNull)
                    .mapToDouble(Double::doubleValue).toArray();
            int n = group.size();
            double mu = amounts.length > 0 ? java.util.Arrays.stream(amounts).average().orElse(0.0) : 0.0;
            double variance = amounts.length > 0
                    ? java.util.Arrays.stream(amounts).map(a -> (a - mu) * (a - mu)).average().orElse(0.0) : 0.0;
            double sigma = Math.sqrt(variance);
            LocalDate last = group.stream().map(Document::getDate).filter(java.util.Objects::nonNull)
                    .max(LocalDate::compareTo).orElse(s.getLastDate());
            s.setN(n);
            s.setMu(round2(mu));
            s.setSigma(round2(sigma));
            s.setCv(mu > 0 ? round2(sigma / mu) : 0.0);
            if (last != null) s.setLastDate(last);
            s.setState(n >= 3 ? SeriesState.READY : SeriesState.LEARNING);
        }
        seriesRepository.saveAll(seriesList);
        log.info("Refreshed {} commande series stats for pipeline {}", seriesList.size(), pipelineId);
    }
    @Transactional(readOnly = true)
    public AutoGroupingResultDTO autoSelectBestGrouping(UUID pipelineId) {
        ScenarioStats scenarioA = scenario(pipelineId, List.of(KEY_GROUP_KEY), "fournisseur", "GROUP_KEY_ONLY");
        ScenarioStats scenarioB = scenario(pipelineId, List.of(KEY_GROUP_KEY, KEY_GROUP_LABEL), "fournisseur+libellé", "GROUP_KEY_LABEL");
        boolean useA = scenarioA.score() <= scenarioB.score();
        ScenarioStats winner = useA ? scenarioA : scenarioB;
        ScenarioStats alternate = useA ? scenarioB : scenarioA;
        AutoGroupingResultDTO result = new AutoGroupingResultDTO();
        result.setSelectedGroupCols(winner.groupCols());
        result.setDecision(winner.decision());
        result.setExplanation(groupingExplanation(winner, alternate));
        result.setSeriesCount(winner.series().size());
        result.setAvgCv(winner.avgCv());
        result.setFlaggedCount((int) winner.flagged());
        result.setNoiseCount((int) winner.noise());
        result.setAltSeriesCount(alternate.series().size());
        result.setAltAvgCv(alternate.avgCv());
        result.setAltFlaggedCount((int) alternate.flagged());
        result.setAltNoiseCount((int) alternate.noise());
        result.setSeries(winner.series());
        return result;
    }

    private ScenarioStats scenario(UUID pipelineId, List<String> groupCols, String label, String decision) {
        List<SeriesDTO> series = buildPreviewFromImported(pipelineId, groupCols);
        double avgCv = series.stream().mapToDouble(s -> s.getCv() != null ? s.getCv() : 0).average().orElse(0);
        long flagged = series.stream().filter(s -> Boolean.TRUE.equals(s.getFlagged())).count();
        long noise = series.stream().mapToLong(s -> s.getIgnoredDocumentIds() != null ? s.getIgnoredDocumentIds().size() : 0).sum();
        return new ScenarioStats(groupCols, series, avgCv, flagged, noise, avgCv * 100 + flagged * 5 + noise * 0.1, label, decision);
    }

    private String groupingExplanation(ScenarioStats winner, ScenarioStats alternate) {
        return String.format(
            "Groupement '%s' sélectionné automatiquement : %d séries, CV moyen=%.3f, %d signalées, %d bruit " +
            "(vs '%s' : %d séries, CV=%.3f, %d signalées, %d bruit)",
            winner.label(), winner.series().size(), winner.avgCv(), winner.flagged(), winner.noise(),
            alternate.label(), alternate.series().size(), alternate.avgCv(), alternate.flagged(), alternate.noise()
        );
    }
    private Pipeline loadPipeline(UUID pipelineId, UUID tenantId) {
        return pipelineRepository.findByIdAndTenantId(pipelineId, tenantId)
                .orElseThrow(() -> new PipelineNotFoundException(pipelineId.toString()));
    }

    private PipelineConfigDTO deserializeConfig(Pipeline pipeline) {
        try {
            return objectMapper.readValue(pipeline.getConfigJson(), PipelineConfigDTO.class);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to deserialize pipeline config: " + e.getMessage(), e);
        }
    }
}
