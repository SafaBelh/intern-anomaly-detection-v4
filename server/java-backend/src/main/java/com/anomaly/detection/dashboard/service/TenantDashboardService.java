package com.anomaly.detection.dashboard.service;

import com.anomaly.detection.dashboard.dto.StatsDTO;
import com.anomaly.detection.tenant.dto.TenantChartsDTO;
import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.document.enums.DocumentStatus;
import com.anomaly.detection.series.enums.Severity;
import com.anomaly.detection.alert.repository.AlertRepository;
import com.anomaly.detection.document.repository.DocumentRepository;
import com.anomaly.detection.pipeline.repository.PipelineRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class TenantDashboardService {

    private static final Logger log = LoggerFactory.getLogger(TenantDashboardService.class);
    private static final int SCATTER_CAP = 300;
    private static final int GROUP_CAP = 20;

    private final DocumentRepository documentRepository;
    private final AlertRepository alertRepository;
    private final PipelineRepository pipelineRepository;
    private final tools.jackson.databind.ObjectMapper objectMapper;

    public TenantDashboardService(DocumentRepository documentRepository,
                                  AlertRepository alertRepository,
                                  PipelineRepository pipelineRepository,
                                  tools.jackson.databind.ObjectMapper objectMapper) {
        this.documentRepository = documentRepository;
        this.alertRepository = alertRepository;
        this.pipelineRepository = pipelineRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public TenantChartsDTO charts(UUID tenantId) {
        TenantChartsDTO dto = new TenantChartsDTO();

        List<Object[]> groupRows = documentRepository.groupBreakdownByTenantId(tenantId);
        List<TenantChartsDTO.GroupStat> groups = new ArrayList<>();
        for (Object[] r : groupRows) {
            long total = ((Number) r[1]).longValue();
            long anomalies = ((Number) r[3]).longValue();
            double rate = total > 0 ? Math.round((anomalies * 1000.0 / total)) / 10.0 : 0.0;
            groups.add(new TenantChartsDTO.GroupStat(
                    r[0] == null ? "—" : r[0].toString(),
                    total, anomalies,
                    ((Number) r[2]).doubleValue(),
                    ((Number) r[4]).doubleValue(),
                    rate));
            if (groups.size() >= GROUP_CAP) break;
        }
        dto.setGroupBreakdown(groups);
        dto.setGroupCount(groupRows.size());

        List<TenantChartsDTO.Bucket> buckets = new ArrayList<>();
        buckets.add(new TenantChartsDTO.Bucket("0–500€", documentRepository.countByTenantIdAndAmountLessThan(tenantId, 500)));
        buckets.add(new TenantChartsDTO.Bucket("500–2k€", documentRepository.countByTenantIdAndAmountGreaterThanEqualAndAmountLessThan(tenantId, 500, 2000)));
        buckets.add(new TenantChartsDTO.Bucket("2k–10k€", documentRepository.countByTenantIdAndAmountGreaterThanEqualAndAmountLessThan(tenantId, 2000, 10000)));
        buckets.add(new TenantChartsDTO.Bucket("10k€+", documentRepository.countByTenantIdAndAmountGreaterThanEqual(tenantId, 10000)));
        dto.setAmountDistribution(buckets);

        List<Object[]> scatterRows = documentRepository.scatterSampleByTenantId(tenantId, PageRequest.of(0, SCATTER_CAP));
        List<TenantChartsDTO.ScatterPoint> scatter = new ArrayList<>();
        int idx = 0;
        for (Object[] r : scatterRows) {
            double amount = r[1] == null ? 0 : ((Number) r[1]).doubleValue();
            boolean isAnomaly = r[2] == DocumentStatus.ANOMALY;
            scatter.add(new TenantChartsDTO.ScatterPoint(idx++, Math.round(amount), isAnomaly, r[0] == null ? "—" : r[0].toString()));
        }
        dto.setScatter(scatter);

        buildPipelineRadar(tenantId, dto);

        dto.setAlertsBySeverity(alertRepository.countBySeverityGroupedByTenantId(tenantId).stream().map(StatsDTO::toTypeCount).toList());
        dto.setAlertsByType(alertRepository.countByTypeGroupedByTenantId(tenantId).stream().map(StatsDTO::toTypeCount).toList());
        dto.setAlertsTotal(alertRepository.countByTenantId(tenantId));
        dto.setAlertsCritical(alertRepository.countByTenantIdAndSeverity(tenantId, Severity.CRITIQUE));

        return dto;
    }

    private void buildPipelineRadar(UUID tenantId, TenantChartsDTO dto) {
        List<Pipeline> pipelines = pipelineRepository.findAllByTenantId(tenantId);

        record Raw(String name, long volume, double rate, double tolerance, double freshness) {}
        List<Raw> raws = new ArrayList<>();
        long maxVolume = 1;
        double maxTolerance = 1;
        for (Pipeline p : pipelines) {
            long volume = documentRepository.countByTenantIdAndPipelineId(tenantId, p.getId());
            long anomalies = documentRepository.countByTenantIdAndPipelineIdAndStatus(tenantId, p.getId(), DocumentStatus.ANOMALY);
            double rate = volume > 0 ? (double) anomalies / volume : 0.0;
            double tolerance = readTolerancePct(p);
            double freshness = freshnessScore(p.getLastRunAt());
            raws.add(new Raw(slice(p.getName()), volume, rate, tolerance, freshness));
            maxVolume = Math.max(maxVolume, volume);
            maxTolerance = Math.max(maxTolerance, tolerance);
        }

        List<String> names = raws.stream().map(Raw::name).toList();
        String[] metrics = { "Volume", "Taux anomalie", "Tolérance", "Fraîcheur" };
        List<Map<String, Object>> rows = new ArrayList<>();
        for (String metric : metrics) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("metric", metric);
            for (Raw r : raws) {
                int v;
                switch (metric) {
                    case "Volume" -> v = (int) Math.round(r.volume() * 100.0 / maxVolume);
                    case "Taux anomalie" -> v = (int) Math.min(100, Math.round(r.rate() * 1000));
                    case "Tolérance" -> v = (int) Math.round(r.tolerance() * 100.0 / maxTolerance);
                    default -> v = (int) Math.round(r.freshness());
                }
                row.put(r.name(), v);
            }
            rows.add(row);
        }
        dto.setPipelineRadar(rows);
        dto.setRadarPipelines(names);
    }

    private double readTolerancePct(Pipeline p) {
        if (p.getConfigJson() == null || p.getConfigJson().isBlank()) return 0;
        try {
            PipelineConfigDTO cfg = objectMapper.readValue(p.getConfigJson(), PipelineConfigDTO.class);
            return cfg.getTolerancePct() != null ? cfg.getTolerancePct() : 0;
        } catch (Exception e) {
            log.debug("Could not parse config for pipeline {} radar tolerance: {}", p.getId(), e.getMessage());
            return 0;
        }
    }

    private double freshnessScore(Instant lastRunAt) {
        if (lastRunAt == null) return 0;
        double days = ChronoUnit.HOURS.between(lastRunAt, Instant.now()) / 24.0;
        double score = (1 - days / 7.0) * 100;
        return Math.clamp(score, 0, 100);
    }

    private String slice(String name) {
        if (name == null) return "—";
        return name.length() > 10 ? name.substring(0, 10) : name;
    }
}
