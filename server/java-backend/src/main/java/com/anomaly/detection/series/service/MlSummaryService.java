package com.anomaly.detection.series.service;

import com.anomaly.detection.config.TenantContext;
import com.anomaly.detection.series.dto.MlSummaryDTO;
import com.anomaly.detection.series.entity.Anomaly;
import com.anomaly.detection.document.entity.Document;
import com.anomaly.detection.series.entity.Series;
import com.anomaly.detection.document.enums.DocumentStatus;
import com.anomaly.detection.series.repository.AnomalyRepository;
import com.anomaly.detection.document.repository.DocumentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

import static com.anomaly.detection.common.util.NumberUtil.round2;

@Service
public class MlSummaryService {

    private static final String KEY_COUNT = "count";

    private static final int SCATTER_CAP = 400;

    private final SeriesService seriesService;
    private final DocumentRepository documentRepository;
    private final AnomalyRepository anomalyRepository;

    public MlSummaryService(SeriesService seriesService, DocumentRepository documentRepository,
                            AnomalyRepository anomalyRepository) {
        this.seriesService = seriesService;
        this.documentRepository = documentRepository;
        this.anomalyRepository = anomalyRepository;
    }

    private static final class DocumentStats {
        double totalAmount;
        double suspiciousAmount;
        int anomalyCount;
        Set<String> groups = new HashSet<>();
        Map<String, int[]> groupMap = new HashMap<>();
        Map<String, Integer> monthlyTotal = new TreeMap<>();
        Map<String, Integer> monthlyAnomaly = new TreeMap<>();
    }

    @Transactional(readOnly = true)
    public MlSummaryDTO summarise(UUID pipelineId) {
        UUID tenantId = TenantContext.getTenantId();
        MlSummaryDTO d = new MlSummaryDTO();

        List<Series> series = seriesService.getAllEntitiesForPipeline(pipelineId, tenantId);
        List<Document> documents = documentRepository.findAllByTenantIdAndPipelineId(tenantId, pipelineId);
        List<UUID> seriesIds = series.stream().map(Series::getId).toList();

        d.setSeriesCount(series.size());
        d.setTotalDocuments(documents.size());
        d.setMinDocuments(3);

        DocumentStats stats = documentStats(documents);
        applyDocumentStats(d, documents, stats);
        d.setMonthly(monthlyRows(stats));

        d.setGroupVolume(stats.groupMap.entrySet().stream()
                .sorted((a, b) -> b.getValue()[0] - a.getValue()[0]).limit(7)
                .map(e -> mapOf("name", e.getKey(), KEY_COUNT, e.getValue()[0])).toList());
        d.setGroupAnomalyRates(stats.groupMap.entrySet().stream()
                .map(e -> {
                    int tot = e.getValue()[0];
                    int an = e.getValue()[1];
                    double rate = tot > 0 ? Math.round((double) an / tot * 1000.0) / 10.0 : 0;
                    return mapOf("name", e.getKey(), "rate", rate, "anomalies", an, "total", tot);
                })
                .sorted((a, b) -> Double.compare((double) b.get("rate"), (double) a.get("rate"))).limit(8).toList());

        d.setAnomalyByType(anomalyByType(tenantId, seriesIds, stats.anomalyCount));
        applySeriesCharts(d, series);

        List<Anomaly> anomalies = seriesIds.isEmpty() ? List.of()
                : anomalyRepository.findAllByTenantIdAndSeriesIdIn(tenantId, seriesIds);
        d.setScoreDistribution(scoreDistribution(anomalies));
        d.setScatter(scatter(documents));
        return d;
    }

    private DocumentStats documentStats(List<Document> documents) {
        DocumentStats stats = new DocumentStats();
        for (Document inv : documents) addDocumentStats(stats, inv);
        return stats;
    }

    private void addDocumentStats(DocumentStats stats, Document inv) {
        double amt = inv.getAmount() != null ? inv.getAmount() : 0;
        stats.totalAmount += amt;
        String group = inv.getGroupKey() != null ? inv.getGroupKey() : "—";
        stats.groups.add(group);
        int[] sc = stats.groupMap.computeIfAbsent(group, k -> new int[2]);
        sc[0]++;
        String month = inv.getDate() != null ? inv.getDate().toString().substring(0, 7) : "—";
        stats.monthlyTotal.merge(month, 1, Integer::sum);
        if (inv.getStatus() == DocumentStatus.ANOMALY) {
            stats.anomalyCount++;
            stats.suspiciousAmount += amt;
            sc[1]++;
            stats.monthlyAnomaly.merge(month, 1, Integer::sum);
        }
    }

    private void applyDocumentStats(MlSummaryDTO dto, List<Document> documents, DocumentStats stats) {
        dto.setTotalAmount(round2(stats.totalAmount));
        dto.setSuspiciousAmount(round2(stats.suspiciousAmount));
        dto.setAnomalies(stats.anomalyCount);
        dto.setAnomalyRate(documents.isEmpty() ? 0 : (double) stats.anomalyCount / documents.size());
        dto.setGroupCount(stats.groups.size());
    }

    private List<Map<String, Object>> monthlyRows(DocumentStats stats) {
        List<Map<String, Object>> monthly = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : stats.monthlyTotal.entrySet()) {
            String month = entry.getKey();
            monthly.add(mapOf("month", month, "total", entry.getValue(), "anomalies", stats.monthlyAnomaly.getOrDefault(month, 0)));
        }
        return monthly;
    }

    private List<Map<String, Object>> anomalyByType(UUID tenantId, List<UUID> seriesIds, int anomalyCount) {
        List<Map<String, Object>> byType = new ArrayList<>();
        if (seriesIds.isEmpty()) return byType;
        for (Object[] r : anomalyRepository.countByTypeForSeries(tenantId, seriesIds)) {
            int c = ((Number) r[1]).intValue();
            byType.add(mapOf("type", String.valueOf(r[0]), KEY_COUNT, c,
                    "pct", anomalyCount > 0 ? Math.round((double) c / anomalyCount * 100.0) / 100.0 : 0));
        }
        return byType;
    }

    private void applySeriesCharts(MlSummaryDTO dto, List<Series> series) {
        List<Map<String, Object>> cv = new ArrayList<>();
        List<Map<String, Object>> bands = new ArrayList<>();
        for (Series s : series) {
            String name = (s.getGroupKey() != null ? s.getGroupKey() : "") +
                    (s.getGroupLabel() != null ? " - " + s.getGroupLabel() : "");
            cv.add(mapOf("name", trim16(name), "cv", round2((s.getCv() != null ? s.getCv() : 0) * 100)));
            double mu = s.getMu() != null ? s.getMu() : 0;
            double tol = s.getTolerancePct() != null ? s.getTolerancePct() : 10;
            bands.add(mapOf("name", trim16(name), "mu", Math.round(mu),
                    "low", Math.round(mu * (1 - tol / 100)), "high", Math.round(mu * (1 + tol / 100))));
        }
        dto.setCvBySeries(cv);
        dto.setMuBands(bands);
    }

    private List<Map<String, Object>> scoreDistribution(List<Anomaly> anomalies) {
        int[] scoreBins = new int[10];
        for (Anomaly a : anomalies) {
            double score = a.getScore() != null ? a.getScore() : 0;
            int idx = Math.clamp((int) Math.floor((score - 70) / 3), 0, 9);
            scoreBins[idx]++;
        }
        List<Map<String, Object>> dist = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            dist.add(mapOf("range", (70 + i * 3) + "-" + (73 + i * 3) + "%", "mid", 71.5 + i * 3, KEY_COUNT, scoreBins[i]));
        }
        return dist;
    }

    private List<Map<String, Object>> scatter(List<Document> documents) {
        List<Map<String, Object>> scatter = new ArrayList<>();
        int idx = 0;
        int normalStep = Math.max(1, documents.size() / SCATTER_CAP);
        for (Document inv : documents) {
            boolean isAnom = inv.getStatus() == DocumentStatus.ANOMALY;
            if (isAnom || idx % normalStep == 0) {
                scatter.add(mapOf("x", scatter.size(), "y", inv.getAmount() != null ? inv.getAmount() : 0, "isAnomaly", isAnom));
            }
            idx++;
            if (scatter.size() >= SCATTER_CAP * 2) break;
        }
        return scatter;
    }

    private static Map<String, Object> mapOf(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) m.put(String.valueOf(kv[i]), kv[i + 1]);
        return m;
    }

    private static String trim16(String s) { return s != null && s.length() > 16 ? s.substring(0, 16) : s; }

}
