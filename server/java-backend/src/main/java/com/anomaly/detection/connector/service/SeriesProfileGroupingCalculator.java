package com.anomaly.detection.connector.service;

import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Service
public class SeriesProfileGroupingCalculator {

    private static final String KEY_QUALITY = "quality";
    private static final String KEY_SUBSCORES = "subscores";

    private static final double W_AMOUNT = 0.30;
    private static final double W_SUPPORT = 0.20;
    private static final double W_SIGNAL = 0.20;
    private static final double W_RHYTHM = 0.15;
    private static final double W_SEASON = 0.10;
    private static final double W_STATION = 0.05;
    private static final int MIN_SERIES_N = 3;
    private static final int VIABLE_N = 12;
    private static final int MAX_COMBOS = 40;
    private static final int TOP_SERIES = 40;

    private final SeriesProfileMath math;

    public SeriesProfileGroupingCalculator(SeriesProfileMath math) {
        this.math = math;
    }

    List<List<String>> buildCombos(List<String> dims) {
        List<List<String>> combos = new ArrayList<>();
        int n = dims.size();
        int maxSize = Math.min(3, n);
        for (int size = 1; size <= maxSize; size++) {
            addCombosOfSize(dims, size, 0, new ArrayList<>(), combos);
        }
        if (combos.size() > MAX_COMBOS) {
            combos.removeIf(c -> c.size() > 2);
        }
        return combos.size() > MAX_COMBOS ? combos.subList(0, MAX_COMBOS) : combos;
    }

    private void addCombosOfSize(List<String> dims, int size, int start, List<String> current, List<List<String>> out) {
        if (current.size() == size) { out.add(new ArrayList<>(current)); return; }
        for (int i = start; i < dims.size(); i++) {
            current.add(dims.get(i));
            addCombosOfSize(dims, size, i + 1, current, out);
            current.removeLast();
        }
    }

    private static final class GroupAcc {
        final List<Double> amounts = new ArrayList<>();
        final List<Integer> days = new ArrayList<>();
    }

    private static final class FastStatsAcc {
        int seriesCount;
        int viableCount;
        int docsInViable;
        int singletonDocs;
        double qualityWeightedSum;
        final List<Double> viableQualities = new ArrayList<>();
        final List<Double> viableRcv = new ArrayList<>();
        final List<Double> viableGapCv = new ArrayList<>();
        final List<Double> groupSizes = new ArrayList<>();
    }

    private static final class GapStats {
        int[] days;
        Double gapMean;
        Double gapCv;
        Double burstiness;
    }

    private static final class MonthlyStats {
        TreeMap<YearMonth, double[]> monthly;
        int activeMonths;
        double[] monthlyMeans;
        double[] monthlySums;
        double strength;
        boolean seasonal;
        boolean stationary;
        double acf1;
        double acf12;
    }

    private static final class QualityScores {
        double amount;
        double support;
        double signal;
        double rhythm;
        double seasonality;
        double stationarity;
        double quality;
    }

    private Map<String, GroupAcc> groupRows(List<SeriesProfileDataFetcher.Row> rows, List<String> allDims, List<String> combo) {
        int[] idx = combo.stream().mapToInt(allDims::indexOf).toArray();
        Map<String, GroupAcc> groups = new HashMap<>();
        StringBuilder key = new StringBuilder(64);
        for (SeriesProfileDataFetcher.Row row : rows) {
            key.setLength(0);
            for (int i = 0; i < idx.length; i++) {
                if (i > 0) key.append(" · ");
                key.append(row.dims()[idx[i]]);
            }
            groups.computeIfAbsent(key.toString(), k -> new GroupAcc());
            GroupAcc acc = groups.get(key.toString());
            acc.amounts.add(row.amount());
            acc.days.add(row.epochDay());
        }
        return groups;
    }

    Map<String, Object> fastGroupingStats(List<SeriesProfileDataFetcher.Row> rows, List<String> allDims, List<String> combo,
                                          Map<String, String> labels) {
        Map<String, GroupAcc> groups = groupRows(rows, allDims, combo);
        int totalDocs = rows.size();
        FastStatsAcc stats = new FastStatsAcc();

        for (GroupAcc acc : groups.values()) {
            accumulateFastStats(stats, acc);
        }

        double coverage = totalDocs > 0 ? (double) stats.docsInViable / totalDocs : 0;
        double weightedQuality = stats.docsInViable > 0 ? stats.qualityWeightedSum / stats.docsInViable : 0;
        double score = weightedQuality * (0.5 + 0.5 * coverage);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", String.join("+", combo));
        out.put("columns", combo);
        out.put("label", combo.stream().map(c -> labels.getOrDefault(c, c)).reduce((a, b) -> a + " × " + b).orElse(""));
        out.put("score", math.round(score, 2));
        out.put("coverage", math.round(coverage * 100, 1));
        out.put("seriesCount", stats.seriesCount);
        out.put("viableSeriesCount", stats.viableCount);
        out.put("docsInViable", stats.docsInViable);
        out.put("weightedQuality", math.round(weightedQuality, 2));
        out.put("medianQuality", medianOrNull(stats.viableQualities, 2));
        out.put("medianRobustCv", medianOrNull(stats.viableRcv, 4));
        out.put("medianGapCv", medianOrNull(stats.viableGapCv, 4));
        out.put("gini", math.round(math.gini(math.toArray(stats.groupSizes)), 4));
        out.put("singletonPct", math.round(totalDocs > 0 ? 100.0 * stats.singletonDocs / groups.size() : 0, 1));
        out.put("groupCount", groups.size());
        return out;
    }

    private void accumulateFastStats(FastStatsAcc stats, GroupAcc acc) {
        int n = acc.amounts.size();
        stats.groupSizes.add((double) n);
        if (n == 1) stats.singletonDocs++;
        if (n < MIN_SERIES_N) return;
        stats.seriesCount++;
        Double robustCv = math.robustCv(math.toArray(acc.amounts));
        Double gapCv = math.gapCv(acc.days);
        double quality = fastQuality(n, robustCv, gapCv);
        if (n >= VIABLE_N) {
            stats.viableCount++;
            stats.docsInViable += n;
            stats.qualityWeightedSum += n * quality;
            stats.viableQualities.add(quality);
            if (robustCv != null) stats.viableRcv.add(robustCv);
            if (gapCv != null) stats.viableGapCv.add(gapCv);
        }
    }

    private double fastQuality(int n, Double robustCv, Double gapCv) {
        double sAmt = robustCv != null ? 1.0 / (1.0 + robustCv) : 0.0;
        double sSup = Math.min(1.0, n / 24.0);
        double sSig = n >= VIABLE_N ? 0.4 : 0.0;
        double sRhy = gapCv != null ? 1.0 / (1.0 + gapCv) : 0.0;
        return 100 * (W_AMOUNT * sAmt + W_SUPPORT * sSup + W_SIGNAL * sSig
                + W_RHYTHM * sRhy + W_SEASON * 0.0 + W_STATION * 0.4);
    }

    private Object medianOrNull(List<Double> values, int precision) {
        return values.isEmpty() ? null : math.round(math.median(math.toArray(values)), precision);
    }

    Map<String, Object> detailedGrouping(List<SeriesProfileDataFetcher.Row> rows, List<String> allDims, List<String> combo,
                                         Map<String, String> labels) {
        Map<String, GroupAcc> groups = groupRows(rows, allDims, combo);
        List<Map<String, Object>> series = qualifyingSeries(groups);
        sortDetailedSeries(series);
        List<Map<String, Object>> top = topSeries(series);

        Map<String, Object> base = fastGroupingStats(rows, allDims, combo, labels);
        long seasonalCount = top.stream().filter(s -> Boolean.TRUE.equals(s.get("seasonal"))).count();

        base.put("series", top);
        base.put(KEY_SUBSCORES, medianSubscores(top));
        base.put("seasonalSeriesCount", seasonalCount);
        base.put("heatmap", heatmap(top));
        base.put("qualityHistogram", qualityHistogram(series));
        return base;
    }

    private List<Map<String, Object>> qualifyingSeries(Map<String, GroupAcc> groups) {
        List<Map<String, Object>> series = new ArrayList<>();
        for (Map.Entry<String, GroupAcc> entry : groups.entrySet()) {
            if (entry.getValue().amounts.size() >= MIN_SERIES_N) {
                series.add(seriesStats(entry.getKey(), entry.getValue()));
            }
        }
        return series;
    }

    private void sortDetailedSeries(List<Map<String, Object>> series) {
        series.sort((a, b) -> {
            boolean va = (int) a.get("n") >= VIABLE_N;
            boolean vb = (int) b.get("n") >= VIABLE_N;
            if (va != vb) return va ? -1 : 1;
            int q = Double.compare((double) b.get(KEY_QUALITY), (double) a.get(KEY_QUALITY));
            return q != 0 ? q : Integer.compare((int) b.get("n"), (int) a.get("n"));
        });
    }

    private List<Map<String, Object>> topSeries(List<Map<String, Object>> series) {
        return series.size() > TOP_SERIES ? series.subList(0, TOP_SERIES) : series;
    }

    private Map<String, Object> medianSubscores(List<Map<String, Object>> top) {
        Map<String, Object> subscores = new LinkedHashMap<>();
        for (String key : List.of("amount", "support", "signal", "rhythm", "seasonality", "stationarity")) {
            subscores.put(key, medianSubscore(top, key));
        }
        return subscores;
    }

    private Object medianSubscore(List<Map<String, Object>> top, String key) {
        List<Double> values = new ArrayList<>();
        for (Map<String, Object> s : top) {
            if ((int) s.get("n") < VIABLE_N) continue;
            Object sub = ((Map<?, ?>) s.get(KEY_SUBSCORES)).get(key);
            if (sub instanceof Number num) values.add(num.doubleValue());
        }
        return values.isEmpty() ? 0 : math.round(math.median(math.toArray(values)), 3);
    }

    private List<Map<String, Object>> qualityHistogram(List<Map<String, Object>> series) {
        String[] labels = {"0–20", "20–40", "40–55", "55–70", "70–100"};
        double[] bounds = {20, 40, 55, 70, 101};
        int[] counts = new int[labels.length];
        for (Map<String, Object> s : series) {
            double q = ((Number) s.get(KEY_QUALITY)).doubleValue();
            for (int b = 0; b < bounds.length; b++) {
                if (q < bounds[b]) { counts[b]++; break; }
            }
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (int i = 0; i < labels.length; i++) {
            Map<String, Object> bucket = new LinkedHashMap<>();
            bucket.put("label", labels[i]);
            bucket.put("count", counts[i]);
            out.add(bucket);
        }
        return out;
    }

    private Map<String, Object> seriesStats(String key, GroupAcc acc) {
        int n = acc.amounts.size();
        double[] amounts = math.toArray(acc.amounts);
        double med = math.median(amounts);
        double mad = math.mad(amounts, med);
        Double robustCv = Math.abs(med) > 1e-9 ? Math.abs(mad / med) : null;
        GapStats gaps = gapStats(acc.days);
        MonthlyStats monthly = monthlyStats(acc);
        double[] mk = math.mannKendall(monthly.monthlySums);
        Double sen = monthly.monthlySums.length >= 4 ? math.senSlope(monthly.monthlySums) : null;
        QualityScores scores = qualityScores(n, robustCv, gaps.gapCv, monthly);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("key", key);
        out.put("n", n);
        out.put("firstDate", LocalDate.ofEpochDay(gaps.days[0]).toString());
        out.put("lastDate", LocalDate.ofEpochDay(gaps.days[gaps.days.length - 1]).toString());
        out.put("activeMonths", monthly.activeMonths);
        out.put("median", math.round(med, 2));
        out.put("robustCv", robustCv == null ? null : math.round(robustCv, 4));
        out.put("gapMeanDays", gaps.gapMean == null ? null : math.round(gaps.gapMean, 1));
        out.put("gapCv", gaps.gapCv == null ? null : math.round(gaps.gapCv, 4));
        out.put("burstiness", gaps.burstiness == null ? null : math.round(gaps.burstiness, 3));
        out.put("seasonalityStrength", math.round(monthly.strength, 3));
        out.put("seasonal", monthly.seasonal);
        out.put("acf12", math.round(monthly.acf12, 3));
        out.put("trendP", math.round(mk[1], 4));
        out.put("trendSlope", sen == null ? null : math.round(sen, 3));
        out.put("trendDirection", trendDirection(mk));
        out.put("stationary", monthly.stationary);
        Map<String, Object> subscores = new LinkedHashMap<>();
        subscores.put("amount", math.round(scores.amount, 3));
        subscores.put("support", math.round(scores.support, 3));
        subscores.put("signal", math.round(scores.signal, 3));
        subscores.put("rhythm", math.round(scores.rhythm, 3));
        subscores.put("seasonality", math.round(scores.seasonality, 3));
        subscores.put("stationarity", math.round(scores.stationarity, 3));
        out.put(KEY_SUBSCORES, subscores);
        out.put(KEY_QUALITY, math.round(scores.quality, 1));
        out.put("qualityLabel", math.qualityLabel(scores.quality));
        out.put("verdict", math.verdict(robustCv, gaps.gapCv, gaps.gapMean, monthly.seasonal, n, VIABLE_N));
        out.put("sparkline", math.sparkline(monthly.monthly));
        out.put("monthProfile", math.monthProfile(monthly.monthly));
        return out;
    }

    private GapStats gapStats(List<Integer> rawDays) {
        GapStats stats = new GapStats();
        stats.days = rawDays.stream().mapToInt(Integer::intValue).sorted().toArray();
        double[] gaps = math.gaps(stats.days);
        stats.gapMean = gaps.length > 0 ? math.mean(gaps) : null;
        stats.gapCv = math.gapCv(rawDays);
        stats.burstiness = burstiness(stats.gapMean, gaps);
        return stats;
    }

    private Double burstiness(Double gapMean, double[] gaps) {
        if (gapMean == null || gaps.length < 2) return null;
        double sd = math.std(gaps);
        return sd + gapMean > 0 ? (sd - gapMean) / (sd + gapMean) : null;
    }

    private MonthlyStats monthlyStats(GroupAcc acc) {
        MonthlyStats stats = new MonthlyStats();
        stats.monthly = monthlyTotals(acc);
        stats.activeMonths = stats.monthly.size();
        stats.monthlyMeans = stats.monthly.values().stream().mapToDouble(c -> c[0] / c[1]).toArray();
        stats.monthlySums = stats.monthly.values().stream().mapToDouble(c -> c[0]).toArray();
        if (stats.activeMonths >= 24) {
            int[] monthOfYear = stats.monthly.keySet().stream().mapToInt(YearMonth::getMonthValue).toArray();
            stats.strength = math.seasonalityStrength(stats.monthlyMeans, monthOfYear);
            stats.seasonal = stats.strength >= 0.3;
        }
        stats.stationary = math.stationaryProxy(stats.monthlyMeans);
        stats.acf1 = math.autocorrelation(stats.monthlySums, 1);
        stats.acf12 = stats.monthlySums.length >= 24 ? math.autocorrelation(stats.monthlySums, 12) : 0;
        return stats;
    }

    private TreeMap<YearMonth, double[]> monthlyTotals(GroupAcc acc) {
        TreeMap<YearMonth, double[]> monthly = new TreeMap<>();
        for (int i = 0; i < acc.amounts.size(); i++) {
            YearMonth ym = YearMonth.from(LocalDate.ofEpochDay(acc.days.get(i)));
            monthly.computeIfAbsent(ym, k -> new double[2]);
            double[] cell = monthly.get(ym);
            cell[0] += acc.amounts.get(i);
            cell[1] += 1;
        }
        return monthly;
    }

    private QualityScores qualityScores(int n, Double robustCv, Double gapCv, MonthlyStats monthly) {
        QualityScores scores = new QualityScores();
        scores.amount = robustCv != null ? 1.0 / (1.0 + robustCv) : 0.0;
        scores.support = Math.min(1.0, n / 24.0);
        scores.signal = math.clamp(Math.max(monthly.acf1, 0) * 0.5 + supportSignal(n, monthly.activeMonths));
        scores.rhythm = gapCv != null ? 1.0 / (1.0 + gapCv) : 0.0;
        scores.seasonality = monthly.activeMonths >= 24 ? math.clamp(monthly.strength) : 0.0;
        scores.stationarity = monthly.stationary ? 1.0 : 0.4;
        scores.quality = 100 * (W_AMOUNT * scores.amount + W_SUPPORT * scores.support + W_SIGNAL * scores.signal
                + W_RHYTHM * scores.rhythm + W_SEASON * scores.seasonality + W_STATION * scores.stationarity);
        return scores;
    }

    private double supportSignal(int n, int activeMonths) {
        if (activeMonths >= 24) return 0.4;
        if (activeMonths >= 12) return 0.3;
        return n >= VIABLE_N ? 0.2 : 0.0;
    }

    private String trendDirection(double[] mk) {
        if (mk[1] >= 0.05) return "stable";
        return mk[0] > 0 ? "hausse" : "baisse";
    }

    private Map<String, Object> heatmap(List<Map<String, Object>> topSeries) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map<String, Object> s : topSeries.subList(0, Math.min(14, topSeries.size()))) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("key", s.get("key"));
            row.put("values", s.get("monthProfile"));
            rows.add(row);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("rows", rows);
        return out;
    }
}
