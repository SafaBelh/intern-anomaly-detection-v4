package com.anomaly.detection.series.service;

import com.anomaly.detection.config.TenantContext;
import com.anomaly.detection.series.entity.Series;
import com.anomaly.detection.common.exception.SeriesNotFoundException;
import com.anomaly.detection.series.repository.SeriesRepository;
import com.anomaly.detection.common.util.JsonUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class SeriesForecastService {

    private static final Logger log = LoggerFactory.getLogger(SeriesForecastService.class);

    private final SeriesRepository seriesRepository;
    private final ObjectMapper objectMapper;

    public SeriesForecastService(SeriesRepository seriesRepository, ObjectMapper objectMapper) {
        this.seriesRepository = seriesRepository;
        this.objectMapper = objectMapper;
    }

    private record NeighborMu(Double previous, Double next, int previousDistance, int nextDistance) {}

    @Transactional(readOnly = true)
    public List<Map<String, Object>> compute(UUID seriesId) {
        UUID tenantId = TenantContext.getTenantId();
        Series series = seriesRepository.findByIdAndTenantId(seriesId, tenantId)
                .orElseThrow(() -> new SeriesNotFoundException(seriesId.toString()));

        if (TenantContext.getExternalId() != null
                && (series.getExternalId() == null
                    || !series.getExternalId().equals(TenantContext.getExternalId())
                    || series.getConnectorId() == null
                    || !series.getConnectorId().equals(TenantContext.getConnectorId()))) {
            throw new SecurityException("Access denied: series mismatch for ERP connection");
        }

        if (series.getMedianGapDays() == null || series.getMedianGapDays() <= 0) {
            throw new IllegalStateException("Series has no median_gap_days — cannot forecast");
        }
        if (series.getLastDate() == null) {
            throw new IllegalStateException("Series has no last_date — cannot forecast");
        }

        LocalDate startDate = Boolean.TRUE.equals(series.getForecastStartToday())
                ? LocalDate.now(ZoneId.systemDefault())
                : series.getLastDate();

        int gap = series.getMedianGapDays();
        int tDays = series.getToleranceDays();
        double mu = series.getMu();
        double tol = series.getTolerancePct();

        Map<Integer, Double> monthlyMuMap = null;
        if (Boolean.TRUE.equals(series.getUseSeasonality()) && series.getMonthlyMu() != null) {
            monthlyMuMap = JsonUtil.read(objectMapper, series.getMonthlyMu(),
                    new TypeReference<Map<Integer, Double>>() {}, null);
        }

        List<Map<String, Object>> forecast = new ArrayList<>();
        LocalDate current = startDate;

        for (int i = 1; i <= 24; i++) {
            current = current.plusDays(gap);

            double pointMu = mu;
            if (monthlyMuMap != null) {
                pointMu = seasonalMonthMu(monthlyMuMap, current.getMonthValue(), mu);
            }

            double low = pointMu * (1 - tol / 100);
            double high = pointMu * (1 + tol / 100);

            Map<String, Object> point = new LinkedHashMap<>();
            point.put("n", i);
            point.put("expected_date", current.toString());
            point.put("window_start", current.minusDays(tDays).toString());
            point.put("window_end", current.plusDays(tDays).toString());
            point.put("expected_amount", Math.round(pointMu * 100.0) / 100.0);
            point.put("low_amount", Math.round(low * 100.0) / 100.0);
            point.put("high_amount", Math.round(high * 100.0) / 100.0);
            forecast.add(point);
        }

        log.debug("Forecast computed for series {}: {} points from {}", seriesId, forecast.size(), startDate);
        return forecast;
    }

    private static double seasonalMonthMu(Map<Integer, Double> monthlyMu, int month, double globalMu) {
        if (monthlyMu == null || monthlyMu.isEmpty()) return globalMu;
        Double exact = monthlyMu.get(month);
        if (exact != null && exact > 0) return exact;
        NeighborMu neighbor = neighborMu(monthlyMu, month);
        return interpolatedMonthMu(monthlyMu, globalMu, neighbor);
    }

    private static NeighborMu neighborMu(Map<Integer, Double> monthlyMu, int month) {
        Double prev = null;
        Double next = null;
        int prevDist = 0;
        int nextDist = 0;
        for (int d = 1; d <= 6; d++) {
            int pm = ((month - 1 - d + 12) % 12) + 1;
            int nm = ((month - 1 + d) % 12) + 1;
            if (prev == null && validMonthMu(monthlyMu, pm)) { prev = monthlyMu.get(pm); prevDist = d; }
            if (next == null && validMonthMu(monthlyMu, nm)) { next = monthlyMu.get(nm); nextDist = d; }
            if (prev != null && next != null) break;
        }
        return new NeighborMu(prev, next, prevDist, nextDist);
    }

    private static boolean validMonthMu(Map<Integer, Double> monthlyMu, int month) {
        Double value = monthlyMu.get(month);
        return value != null && value > 0;
    }

    private static double interpolatedMonthMu(Map<Integer, Double> monthlyMu, double globalMu, NeighborMu neighbor) {
        if (neighbor.previous() != null && neighbor.next() != null) {
            double w = (double) neighbor.previousDistance() / (neighbor.previousDistance() + neighbor.nextDistance());
            return neighbor.previous() + (neighbor.next() - neighbor.previous()) * w;
        }
        if (neighbor.previous() != null) return neighbor.previous();
        if (neighbor.next() != null) return neighbor.next();
        double mean = monthlyMu.values().stream().filter(v -> v != null && v > 0).mapToDouble(Double::doubleValue).average().orElse(globalMu);
        return mean > 0 ? mean : globalMu;
    }
}
