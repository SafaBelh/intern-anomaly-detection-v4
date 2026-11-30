package com.anomaly.detection.tenant.dto;

import com.anomaly.detection.dashboard.dto.StatsDTO;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
public class TenantChartsDTO {

    private List<GroupStat> groupBreakdown;
    private long groupCount;

    private List<Bucket> amountDistribution;

    private List<ScatterPoint> scatter;

    private List<Map<String, Object>> pipelineRadar;
    private List<String> radarPipelines;

    private List<StatsDTO.TypeCount> alertsBySeverity;
    private List<StatsDTO.TypeCount> alertsByType;
    private long alertsTotal;
    private long alertsCritical;

    public record GroupStat(String name, long total, long anomalies, double amount, double anomalyAmount, double rate) {}

    public record Bucket(String range, long count) {}

    public record ScatterPoint(int x, long y, boolean isAnomaly, String name) {}
}
