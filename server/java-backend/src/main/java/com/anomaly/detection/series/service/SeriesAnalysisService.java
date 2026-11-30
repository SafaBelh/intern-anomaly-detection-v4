package com.anomaly.detection.series.service;

import com.anomaly.detection.config.TenantContext;
import com.anomaly.detection.series.dto.SeriesAnalysisDTO;
import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.series.entity.Series;
import com.anomaly.detection.pipeline.enums.PipelineKind;
import com.anomaly.detection.alert.repository.AlertRepository;
import com.anomaly.detection.series.repository.AnomalyRepository;
import com.anomaly.detection.document.repository.DocumentRepository;
import com.anomaly.detection.pipeline.repository.PipelineRepository;
import com.anomaly.detection.budget.service.config.FiscalPeriodResolver;
import com.anomaly.detection.connector.service.ErpConnectorService;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

import static com.anomaly.detection.common.util.NumberUtil.round2;

@Service
public class SeriesAnalysisService {

    private static final Logger log = LoggerFactory.getLogger(SeriesAnalysisService.class);

    private final PipelineRepository pipelineRepository;
    private final SeriesService seriesService;
    private final SeriesForecastService forecastService;
    private final SeriesMonthlyBehaviorService monthlyBehaviorService;
    private final DocumentRepository documentRepository;
    private final AnomalyRepository anomalyRepository;
    private final AlertRepository alertRepository;
    private final ObjectMapper objectMapper;
    private final FiscalPeriodResolver fiscalPeriodResolver;
    private final ErpConnectorService erpConnectorService;

    public SeriesAnalysisService(PipelineRepository pipelineRepository, SeriesService seriesService,
                                  SeriesForecastService forecastService,
                                  SeriesMonthlyBehaviorService monthlyBehaviorService,
                                   DocumentRepository documentRepository, AnomalyRepository anomalyRepository,
                                   AlertRepository alertRepository, ObjectMapper objectMapper,
                                  FiscalPeriodResolver fiscalPeriodResolver, ErpConnectorService erpConnectorService) {
        this.pipelineRepository = pipelineRepository;
        this.seriesService = seriesService;
        this.forecastService = forecastService;
        this.monthlyBehaviorService = monthlyBehaviorService;
        this.documentRepository = documentRepository;
        this.anomalyRepository = anomalyRepository;
        this.alertRepository = alertRepository;
        this.objectMapper = objectMapper;
        this.fiscalPeriodResolver = fiscalPeriodResolver;
        this.erpConnectorService = erpConnectorService;
    }

    private static final class AnalysisContext {
        UUID tenantId;
        PipelineKind kind;
        Pipeline pipeline;
        FiscalPeriodResolver.FiscalPeriod fiscalPeriod;
        Map<UUID, Integer> anomalyCount;
        Map<UUID, Integer> alertCount;
        Map<UUID, double[]> realised;
        LocalDate today;
    }

    @Transactional(readOnly = true)
    public List<SeriesAnalysisDTO> analyse(PipelineKind kind, Integer year) {
        AnalysisContext ctx = analysisContext(kind, year);
        if (ctx.pipeline == null) return List.of();

        List<Series> seriesList = seriesService.getAllEntitiesForPipeline(ctx.pipeline.getId(), ctx.tenantId);
        if (seriesList.isEmpty()) return List.of();
        List<UUID> seriesIds = seriesList.stream().map(Series::getId).toList();
        ctx.anomalyCount = toCountMap(anomalyRepository.countBySeriesIn(ctx.tenantId, seriesIds));
        ctx.alertCount = toCountMap(alertRepository.countBySeriesIn(ctx.tenantId, seriesIds));
        ctx.realised = realisedMap(ctx);

        List<SeriesAnalysisDTO> out = new ArrayList<>();
        for (Series s : seriesList) {
            out.add(seriesAnalysis(s, ctx));
        }
        out.sort((a, b) -> Double.compare(nz(b.getRealisedYtd()), nz(a.getRealisedYtd())));
        return out;
    }

    private AnalysisContext analysisContext(PipelineKind kind, Integer year) {
        AnalysisContext ctx = new AnalysisContext();
        ctx.tenantId = TenantContext.getTenantId();
        ctx.kind = kind;
        ctx.pipeline = resolvePipeline(ctx.tenantId, kind);
        ctx.today = LocalDate.now(ZoneId.systemDefault());
        if (ctx.pipeline != null) {
            Integer fiscalStartMonth = fiscalStartMonth(ctx.pipeline);
            ctx.fiscalPeriod = analysisPeriod(ctx.tenantId, ctx.pipeline, fiscalStartMonth, year);
        }
        return ctx;
    }

    private Map<UUID, double[]> realisedMap(AnalysisContext ctx) {
        Map<UUID, double[]> realised = new HashMap<>();
        if (ctx.kind == PipelineKind.COMMANDE) return realised;
        for (Object[] r : documentRepository.aggregateRealisedBySeries(
                ctx.tenantId, ctx.pipeline.getId(), ctx.fiscalPeriod.start(), ctx.fiscalPeriod.endExclusive())) {
            UUID sid = (UUID) r[0];
            realised.put(sid, new double[]{ ((Number) r[1]).doubleValue(), ((Number) r[2]).doubleValue(), ((Number) r[3]).doubleValue() });
        }
        return realised;
    }

    private SeriesAnalysisDTO seriesAnalysis(Series series, AnalysisContext ctx) {
        SeriesAnalysisDTO dto = baseDto(series, ctx);
        applySeasonality(dto, series);
        List<Map<String, Object>> forecast = forecast(series);
        if (ctx.kind == PipelineKind.COMMANDE) applyCommandeMetrics(dto, series, ctx);
        else applyRealisedMetrics(dto, series, ctx, forecast);
        applyMonthlyForecast(dto, forecast, ctx);
        dto.setStatus(dto.getAnomalyCount() != null && dto.getAnomalyCount() > 0 ? "flagged" : "ok");
        return dto;
    }

    private SeriesAnalysisDTO baseDto(Series series, AnalysisContext ctx) {
        SeriesAnalysisDTO dto = new SeriesAnalysisDTO();
        dto.setId(series.getId().toString());
        dto.setKind(ctx.kind);
        dto.setDimensions(parseDimensions(series.getGroupKey()));
        dto.setGroupLabel(series.getGroupLabel());
        dto.setGroupKey(series.getGroupKey());
        dto.setDisplayName(displayName(series, ctx.kind));
        dto.setMedianGapDays(series.getMedianGapDays());
        dto.setTolerancePct(series.getTolerancePct());
        dto.setToleranceDays(series.getToleranceDays());
        dto.setRhythm(rhythmLabel(series.getMedianGapDays()));
        dto.setMu(round2(series.getMu()));
        dto.setCv(round2(series.getCv()));
        dto.setAnomalyCount(ctx.anomalyCount.getOrDefault(series.getId(), 0));
        dto.setAlertCount(ctx.alertCount.getOrDefault(series.getId(), 0));
        return dto;
    }

    private void applySeasonality(SeriesAnalysisDTO dto, Series series) {
        boolean seasonal = Boolean.TRUE.equals(series.getUseSeasonality());
        dto.setSeasonal(seasonal);
        Map<Integer, Double> monthlyMu = parseMonthlyMu(series.getMonthlyMu());
        dto.setMonthlyMu(monthlyMu);
        if (seasonal && !monthlyMu.isEmpty()) {
            double tol = series.getTolerancePct() != null ? series.getTolerancePct() : 10.0;
            double lo = monthlyMu.values().stream().mapToDouble(Double::doubleValue).min().orElse(series.getMu());
            double hi = monthlyMu.values().stream().mapToDouble(Double::doubleValue).max().orElse(series.getMu());
            dto.setSeasonalLow(round2(lo * (1 - tol / 100)));
            dto.setSeasonalHigh(round2(hi * (1 + tol / 100)));
        } else {
            dto.setAverage(round2(series.getMu()));
        }
    }

    private List<Map<String, Object>> forecast(Series series) {
        if (series.getMedianGapDays() == null || series.getMedianGapDays() <= 0 || series.getLastDate() == null) return null;
        try {
            return forecastService.compute(series.getId());
        } catch (Exception e) {
            log.debug("forecast unavailable for series {}: {}", series.getId(), e.getMessage());
            return null;
        }
    }

    private void applyCommandeMetrics(SeriesAnalysisDTO dto, Series series, AnalysisContext ctx) {
        int n = series.getN() != null ? series.getN() : 0;
        dto.setCount(n);
        dto.setAverage(round2(series.getMu()));
        dto.setTotal(round2(series.getMu() != null ? series.getMu() * n : 0));
        dto.setRealisedYtd(dto.getTotal());
        applyMonthlyBehavior(dto, series, ctx.pipeline.getId());
    }

    private void applyMonthlyBehavior(SeriesAnalysisDTO dto, Series series, UUID pipelineId) {
        try {
            Object rows = monthlyBehaviorService.compute(pipelineId, series.getId()).get("monthlyBehavior");
            if (rows instanceof List<?> list) {
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> typed = (List<Map<String, Object>>) list;
                dto.setMonthlyBehavior(typed);
                List<Integer> anomalyMonths = anomalyMonths(typed);
                if (!anomalyMonths.isEmpty()) dto.setAnomalyMonths(anomalyMonths);
            }
        } catch (Exception e) {
            log.debug("monthly behavior unavailable for commande series {}: {}", series.getId(), e.getMessage());
        }
    }

    private List<Integer> anomalyMonths(List<Map<String, Object>> monthlyBehavior) {
        List<Integer> months = new ArrayList<>();
        for (Map<String, Object> row : monthlyBehavior) {
            boolean spike = Boolean.TRUE.equals(row.get("countAlert")) || Boolean.TRUE.equals(row.get("amountAlert"));
            if (spike && row.get("month") instanceof Number num) months.add(num.intValue());
        }
        return months;
    }

    private void applyRealisedMetrics(SeriesAnalysisDTO dto, Series series, AnalysisContext ctx,
            List<Map<String, Object>> forecast) {
        double[] agg = ctx.realised.getOrDefault(series.getId(), new double[]{0, 0, 0});
        dto.setCount((int) agg[0]);
        dto.setRealisedYtd(round2(agg[1]));
        dto.setSuspiciousAmount(round2(agg[2]));
        if (forecast != null && !forecast.isEmpty()) applyNextForecast(dto, forecast.get(0));
    }

    private void applyNextForecast(SeriesAnalysisDTO dto, Map<String, Object> forecastPoint) {
        dto.setForecastNextDate(String.valueOf(forecastPoint.get("expected_date")));
        Object amt = forecastPoint.get("expected_amount");
        if (amt instanceof Number num) dto.setForecastNextAmount(round2(num.doubleValue()));
    }

    private void applyMonthlyForecast(SeriesAnalysisDTO dto, List<Map<String, Object>> forecast, AnalysisContext ctx) {
        if (forecast == null || forecast.isEmpty()) return;
        Map<Integer, Double> monthlyForecast = new TreeMap<>();
        for (Map<String, Object> p : forecast) {
            LocalDate when = parseForecastDate(p);
            if (when != null && !when.isBefore(ctx.today)) {
                if (!when.isBefore(ctx.fiscalPeriod.endExclusive())) break;
                double amt = p.get("expected_amount") instanceof Number num ? num.doubleValue() : 0;
                monthlyForecast.merge(when.getMonthValue(), amt, Double::sum);
            }
        }
        if (!monthlyForecast.isEmpty()) dto.setMonthlyForecast(monthlyForecast);
    }

    private LocalDate parseForecastDate(Map<String, Object> forecastPoint) {
        try {
            return LocalDate.parse(String.valueOf(forecastPoint.get("expected_date")));
        } catch (Exception _) {
            return null;
        }
    }

    @Transactional(readOnly = true)
    public List<SeriesAnalysisDTO> analyseManual(PipelineKind kind, Integer year, Map<String, Double> budgets) {
        List<SeriesAnalysisDTO> list = analyse(kind, year);
        Map<String, Double> b = budgets != null ? budgets : Map.of();
        for (SeriesAnalysisDTO d : list) {
            Double alloc = b.get(d.getId());
            if (alloc == null) continue;
            double realised = d.getRealisedYtd() != null ? d.getRealisedYtd() : 0;
            d.setBudgetAllocated(round2(alloc));
            d.setBudgetRemaining(round2(alloc - realised));
            double rate = alloc > 0 ? realised / alloc : 0;
            String status;
            if (d.getBudgetRemaining() < 0) status = "exceeded";
            else if (rate >= 0.9) status = "warning";
            else status = "ok";
            d.setStatus(status);
        }
        return list;
    }

    private Integer fiscalStartMonth(Pipeline pipeline) {
        try {
            if (pipeline.getConnectorId() == null) return null;
            var budgetTemplate = erpConnectorService.getBudgetTemplate(pipeline.getConnectorId());
            if (budgetTemplate != null && budgetTemplate.getBudgetSource() != null) return budgetTemplate.getBudgetSource().getFiscalYearStartMonth();
        } catch (Exception _) { /* best-effort read; fall back to default on failure */ }
        return null;
    }

    private FiscalPeriodResolver.FiscalPeriod analysisPeriod(UUID tenantId, Pipeline pipeline,
                                                             Integer fiscalStartMonth, Integer year) {
        if (year != null) return fiscalPeriodResolver.resolveForYear(fiscalStartMonth, year);
        LocalDate maxDate = documentRepository.findMaxDocumentDate(tenantId, pipeline.getId());
        if (maxDate != null) return fiscalPeriodResolver.resolve(fiscalStartMonth, maxDate);
        return fiscalPeriodResolver.resolveForYear(fiscalStartMonth, null);
    }

    private Pipeline resolvePipeline(UUID tenantId, PipelineKind kind) {
        List<Pipeline> all = pipelineRepository.findAllByTenantId(tenantId);
        String externalId = TenantContext.getExternalId();
        UUID connectorId = TenantContext.getConnectorId();
        Pipeline match = null;
        for (Pipeline p : all) {
            if (p.getKind() != kind
                    || (externalId != null && (p.getExternalId() == null || !externalId.equals(p.getExternalId())))
                    || (connectorId != null && p.getConnectorId() != null && !connectorId.equals(p.getConnectorId()))) {
                continue;
            }
            if (match == null || p.getStatus() == com.anomaly.detection.pipeline.enums.PipelineStatus.ACTIVE) match = p;
        }
        return match;
    }

    private String displayName(Series s, PipelineKind kind) {
        String sup = s.getGroupKey() != null ? s.getGroupKey() : "";
        String lbl = s.getGroupLabel();
        if (kind == PipelineKind.COMMANDE) {
            return (lbl != null && !lbl.isBlank() && !lbl.equals(sup)) ? sup + " · " + lbl : sup;
        }

        List<String> parts = new ArrayList<>();
        if (!sup.isBlank()) parts.add(sup);
        for (String v : parseExtras(s.getGroupKeyExtras()).values()) {
            if (v != null && !v.isBlank()) parts.add(v);
        }
        if (lbl != null && !lbl.isBlank()) parts.add(lbl);
        return parts.isEmpty() ? sup : String.join(" · ", parts);
    }

    private Map<String, String> parseExtras(String json) {
        if (json == null || json.isBlank()) return Map.of();
        try { return objectMapper.readValue(json, new TypeReference<Map<String, String>>() {}); }
        catch (Exception _) { return Map.of(); }
    }

    private Map<Integer, Double> parseMonthlyMu(String json) {
        if (json == null || json.isBlank()) return Map.of();
        try {
            Map<String, Double> raw = objectMapper.readValue(json, new TypeReference<Map<String, Double>>() {});
            Map<Integer, Double> out = new TreeMap<>();
            raw.forEach((k, v) -> { try { out.put(Integer.parseInt(k), v); } catch (Exception _) { /* best-effort read; fall back to default on failure */ } });
            return out;
        } catch (Exception _) { return Map.of(); }
    }

    private Map<UUID, Integer> toCountMap(List<Object[]> rows) {
        Map<UUID, Integer> m = new HashMap<>();
        for (Object[] r : rows) {
            if (r[0] != null) m.put((UUID) r[0], ((Number) r[1]).intValue());
        }
        return m;
    }

    private String rhythmLabel(Integer days) {
        if (days == null || days <= 0) return "—";
        if (days >= 320) return "Annuel";
        if (days >= 150) return "Semestriel";
        if (days >= 75) return "Trimestriel";
        if (days >= 46) return "Bimestriel";
        if (days >= 25) return "Mensuel";
        if (days >= 12) return "Bimensuel";
        if (days >= 5) return "Hebdomadaire";
        return "Quotidien";
    }

    private static List<SeriesAnalysisDTO.Dimension> parseDimensions(String groupKey) {
        List<SeriesAnalysisDTO.Dimension> dims = new ArrayList<>();
        if (groupKey == null || groupKey.isBlank()) return dims;
        for (String part : groupKey.split("\\|", -1)) {
            if (part.isBlank()) continue;
            int eq = part.indexOf('=');
            String key = eq >= 0 ? part.substring(0, eq).trim() : part.trim();
            String value = eq >= 0 ? part.substring(eq + 1).trim() : "";
            dims.add(new SeriesAnalysisDTO.Dimension(key, value));
        }
        return dims;
    }

    private static double nz(Double v) {
        return v == null ? 0 : v;
    }
}
