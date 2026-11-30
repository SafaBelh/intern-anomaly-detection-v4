package com.anomaly.detection.connector.service;

import org.springframework.stereotype.Service;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Service
public class SeriesProfileMath {

    double[] toArray(List<Double> values) {
        double[] out = new double[values.size()];
        for (int i = 0; i < out.length; i++) out[i] = values.get(i);
        return out;
    }

    double median(double[] values) {
        double[] sorted = values.clone();
        java.util.Arrays.sort(sorted);
        int n = sorted.length;
        return n % 2 == 1 ? sorted[n / 2] : (sorted[n / 2 - 1] + sorted[n / 2]) / 2.0;
    }

    double mad(double[] values, double med) {
        double[] dev = new double[values.length];
        for (int i = 0; i < values.length; i++) dev[i] = Math.abs(values[i] - med);
        return median(dev);
    }

    Double robustCv(double[] amounts) {
        double med = median(amounts);
        if (Math.abs(med) <= 1e-9) return null;
        return Math.abs(mad(amounts, med) / med);
    }

    double[] gaps(int[] sortedDays) {
        List<Double> gaps = new ArrayList<>();
        for (int i = 1; i < sortedDays.length; i++) {
            int gap = sortedDays[i] - sortedDays[i - 1];
            if (gap > 0) gaps.add((double) gap);
        }
        return toArray(gaps);
    }

    Double gapCv(List<Integer> days) {
        int[] sorted = days.stream().mapToInt(Integer::intValue).sorted().toArray();
        double[] gaps = gaps(sorted);
        if (gaps.length < 2) return null;
        double m = mean(gaps);
        if (m == 0) return null;
        return Math.abs(std(gaps) / m);
    }

    double mean(double[] values) {
        double sum = 0;
        for (double v : values) sum += v;
        return sum / values.length;
    }

    double std(double[] values) {
        if (values.length < 2) return 0;
        double m = mean(values);
        double sum = 0;
        for (double v : values) sum += (v - m) * (v - m);
        return Math.sqrt(sum / (values.length - 1));
    }

    double variance(double[] values) {
        if (values.length < 2) return 0;
        double m = mean(values);
        double sum = 0;
        for (double v : values) sum += (v - m) * (v - m);
        return sum / (values.length - 1);
    }

    double gini(double[] sizes) {
        if (sizes.length == 0) return 0;
        double[] sorted = sizes.clone();
        java.util.Arrays.sort(sorted);
        double total = 0;
        for (double s : sorted) total += s;
        if (total == 0) return 0;
        double weighted = 0;
        for (int i = 0; i < sorted.length; i++) weighted += (2.0 * (i + 1) - sorted.length - 1) * sorted[i];
        return weighted / (sorted.length * total);
    }

    double seasonalityStrength(double[] monthlyMeans, int[] monthOfYear) {
        double[] seasonalMean = new double[13];
        int[] count = new int[13];
        for (int i = 0; i < monthlyMeans.length; i++) {
            seasonalMean[monthOfYear[i]] += monthlyMeans[i];
            count[monthOfYear[i]]++;
        }
        for (int m = 1; m <= 12; m++) if (count[m] > 0) seasonalMean[m] /= count[m];
        double[] resid = new double[monthlyMeans.length];
        for (int i = 0; i < monthlyMeans.length; i++) resid[i] = monthlyMeans[i] - seasonalMean[monthOfYear[i]];
        double varX = variance(monthlyMeans);
        if (varX <= 1e-12) return 0;
        return clamp(1.0 - variance(resid) / varX);
    }

    double autocorrelation(double[] values, int lag) {
        if (values.length <= lag + 2) return 0;
        double m = mean(values);
        double num = 0;
        double den = 0;
        for (int i = 0; i < values.length; i++) den += (values[i] - m) * (values[i] - m);
        if (den == 0 || den <= 1e-12) {
            return 0;
        }
        for (int i = lag; i < values.length; i++) num += (values[i] - m) * (values[i - lag] - m);
        return num / den;
    }

    double[] mannKendall(double[] values) {
        int n = values.length;
        if (n < 8) return new double[]{0, 1};
        long s = 0;
        for (int i = 0; i < n - 1; i++)
            for (int j = i + 1; j < n; j++)
                s += Double.compare(values[j], values[i]);
        double variance = n * (n - 1.0) * (2.0 * n + 5.0) / 18.0;
        if (variance <= 0) return new double[]{Math.signum(s), 1};
        double z;
        if (s > 0) z = (s - 1) / Math.sqrt(variance);
        else if (s < 0) z = (s + 1) / Math.sqrt(variance);
        else z = 0;
        double p = erfc(Math.abs(z) / Math.sqrt(2));
        return new double[]{Math.signum(s), p};
    }

    double senSlope(double[] values) {
        List<Double> slopes = new ArrayList<>();
        int n = values.length;
        int step = Math.max(1, (n * (n - 1) / 2) / 2000);
        int pair = 0;
        for (int i = 0; i < n - 1; i++)
            for (int j = i + 1; j < n; j++) {
                if (pair++ % step != 0) continue;
                slopes.add((values[j] - values[i]) / (j - i));
            }
        return slopes.isEmpty() ? 0 : median(toArray(slopes));
    }

    boolean stationaryProxy(double[] monthlyMeans) {
        int n = monthlyMeans.length;
        if (n < 12) return false;
        double[] h1 = java.util.Arrays.copyOfRange(monthlyMeans, 0, n / 2);
        double[] h2 = java.util.Arrays.copyOfRange(monthlyMeans, n / 2, n);
        double m1 = mean(h1);
        double m2 = mean(h2);
        double pooled = Math.sqrt((variance(h1) + variance(h2)) / 2.0);
        boolean levelStable = pooled > 1e-9
                ? Math.abs(m1 - m2) <= pooled
                : Math.abs(m1 - m2) <= 0.05 * Math.max(Math.abs(m1), 1e-9);
        double v1 = variance(h1);
        double v2 = variance(h2);
        boolean varStable = v1 <= 1e-12 || v2 <= 1e-12 || (v1 / v2 >= 0.25 && v1 / v2 <= 4.0);
        return levelStable && varStable;
    }

    private double erfc(double x) {
        double t = 1.0 / (1.0 + 0.3275911 * x);
        double y = t * (0.254829592 + t * (-0.284496736 + t * (1.421413741 + t * (-1.453152027 + t * 1.061405429))));
        return y * Math.exp(-x * x);
    }

    double clamp(double v) {
        return Math.clamp(v, 0.0, 1.0);
    }

    double round(double v, int digits) {
        double f = Math.pow(10, digits);
        return Math.round(v * f) / f;
    }

    String qualityLabel(double q) {
        if (q >= 70) return "Excellente";
        if (q >= 55) return "Bonne";
        if (q >= 40) return "Moyenne";
        return "Faible";
    }

    String verdict(Double rcv, Double gapCv, Double gapMean, boolean seasonal, int n, int viableN) {
        StringBuilder sb = new StringBuilder();
        sb.append(amountVerdict(rcv));
        sb.append(" · ").append(rhythmVerdict(gapCv, gapMean));
        if (seasonal) sb.append(" · saisonnier");
        if (n < viableN) sb.append(" · historique court (n=").append(n).append(")");
        return sb.toString();
    }

    private String amountVerdict(Double rcv) {
        if (rcv == null) return "Montants non mesurables";
        String label;
        if (rcv <= 0.15) label = "Montants très stables";
        else if (rcv <= 0.4) label = "Montants modérément dispersés";
        else label = "Montants très dispersés";
        return label + " (CV " + round(rcv, 2) + ")";
    }

    private String rhythmVerdict(Double gapCv, Double gapMean) {
        if (gapMean == null) return "rythme inconnu";
        String regularity = regularityLabel(gapCv);
        return "rythme ~" + cadenceLabel(gapMean) + regularity;
    }

    private String regularityLabel(Double gapCv) {
        if (gapCv == null) return "";
        return gapCv <= 0.5 ? " régulier" : " irrégulier";
    }

    private String cadenceLabel(Double gapMean) {
        if (gapMean <= 8) return "hebdomadaire";
        if (gapMean <= 40) return "mensuel";
        if (gapMean <= 100) return "trimestriel";
        return "épisodique";
    }

    List<Double> monthProfile(TreeMap<YearMonth, double[]> monthly) {
        double[] sum = new double[13];
        int[] cnt = new int[13];
        for (Map.Entry<YearMonth, double[]> e : monthly.entrySet()) {
            int m = e.getKey().getMonthValue();
            sum[m] += e.getValue()[0];
            cnt[m]++;
        }
        double max = 0;
        Double[] values = new Double[12];
        for (int m = 1; m <= 12; m++) {
            if (cnt[m] > 0) { values[m - 1] = sum[m] / cnt[m]; max = Math.max(max, Math.abs(values[m - 1])); }
        }
        List<Double> out = new ArrayList<>(12);
        for (Double v : values) out.add(v == null || max == 0 ? null : round(v / max, 3));
        return out;
    }

    List<Double> sparkline(TreeMap<YearMonth, double[]> monthly) {
        List<Double> sums = new ArrayList<>();
        for (double[] cell : monthly.values()) sums.add(cell[0]);
        List<Double> tail = sums.size() > 24 ? sums.subList(sums.size() - 24, sums.size()) : sums;
        double max = tail.stream().mapToDouble(Math::abs).max().orElse(0);
        List<Double> out = new ArrayList<>(tail.size());
        for (double v : tail) out.add(max == 0 ? 0 : round(v / max, 3));
        return out;
    }
}
