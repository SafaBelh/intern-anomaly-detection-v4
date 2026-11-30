package com.anomaly.detection.dashboard.dto;

import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
public class StatsDTO {

    private long tenantsCount;
    private long activePipelinesCount;
    private long totalPipelinesCount;

    private long executionsLast7Days;
    private long failedRunsLast7Days;
    private long successfulRunsLast7Days;

    private long documentsCount;
    private long anomaliesCount;
    private long totalSeries;
    private double totalDocumentAmount;
    private double anomalyDocumentAmount;

    private long totalConnectors;

    private Map<String, Long> alertsByStatus;

    private List<MonthBucket> monthlyTrend;

    private List<TypeCount> anomaliesByType;

    public record MonthBucket(String month, long total, long anomalies, double amount, double anomalyAmount) {}

    public record TypeCount(String type, long count) {}

    public static String yyyyMm(Object year, Object month) {
        int y = year == null ? 0 : ((Number) year).intValue();
        int m = month == null ? 0 : ((Number) month).intValue();
        return String.format("%04d-%02d", y, m);
    }

    public static MonthBucket toMonthBucket(Object[] r) {
        return new MonthBucket(
                yyyyMm(r[0], r[1]),
                ((Number) r[2]).longValue(),
                ((Number) r[3]).longValue(),
                ((Number) r[4]).doubleValue(),
                ((Number) r[5]).doubleValue());
    }

    public static TypeCount toTypeCount(Object[] r) {
        return new TypeCount(r[0] == null ? "autre" : r[0].toString(), ((Number) r[1]).longValue());
    }

    public static List<MonthBucket> lastTwelve(List<MonthBucket> rows) {
        return rows.size() > 12 ? List.copyOf(rows.subList(rows.size() - 12, rows.size())) : rows;
    }
}
