package com.anomaly.detection.engine.checks;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

import static com.anomaly.detection.common.util.NumberUtil.round;

@Component
public class SeasonalSpikeCheck implements DetectionCheck {

    @Override
    public String name() {
        return "VOLUME";
    }

    @Override
    public Category category() {
        return Category.SERIES_PERIOD;
    }

    public record Observation(Integer year, Integer month, double amount) {}

    public record MonthlySpike(
            int month,
            boolean volumeAlert,
            boolean amountAlert,
            double countZ,
            double amountZ,
            double countRatio,
            double amountRatio,
            double historicalCount,
            double currentCount,
            double historicalAmount,
            double currentAmount) {}

    private record SpikeDecision(boolean volumeAlert, boolean amountAlert, double countZ, double amountZ) {}

    public List<MonthlySpike> evaluate(List<Observation> observations, int currentYear) {
        List<Integer> historicalYears = historicalYears(observations, currentYear);
        List<MonthlySpike> result = new ArrayList<>();
        for (int month = 1; month <= 12; month++) {
            result.add(monthlySpike(observations, currentYear, historicalYears, month));
        }
        return result;
    }

    private List<Integer> historicalYears(List<Observation> observations, int currentYear) {
        return observations.stream()
                .map(Observation::year)
                .filter(y -> y != null && y < currentYear)
                .distinct().sorted()
                .toList();
    }

    private MonthlySpike monthlySpike(List<Observation> observations, int currentYear, List<Integer> historicalYears, int month) {
        double[] yearCounts = new double[historicalYears.size()];
        double[] yearAmounts = new double[historicalYears.size()];
        fillHistoryArrays(observations, historicalYears, month, yearCounts, yearAmounts);
        List<Observation> current = observationsFor(observations, currentYear, month);
        double histCount = mean(yearCounts);
        double histAmount = mean(yearAmounts);
        double currentCount = current.size();
        double currentAmount = current.stream().mapToDouble(Observation::amount).sum();
        SpikeDecision decision = spikeDecision(historicalYears.size(), yearCounts, yearAmounts, histCount, histAmount, currentCount, currentAmount);

        return new MonthlySpike(
                month,
                decision.volumeAlert(),
                decision.amountAlert(),
                round(decision.countZ(), 100.0),
                round(decision.amountZ(), 100.0),
                round(ratio(currentCount, histCount), 10.0),
                round(ratio(currentAmount, histAmount), 10.0),
                histCount,
                currentCount,
                histAmount,
                currentAmount);
    }

    private void fillHistoryArrays(List<Observation> observations, List<Integer> historicalYears, int month,
            double[] yearCounts, double[] yearAmounts) {
        for (int i = 0; i < historicalYears.size(); i++) {
            List<Observation> inMonth = observationsFor(observations, historicalYears.get(i), month);
            yearCounts[i] = inMonth.size();
            yearAmounts[i] = inMonth.stream().mapToDouble(Observation::amount).sum();
        }
    }

    private List<Observation> observationsFor(List<Observation> observations, int year, int month) {
        return observations.stream()
                .filter(o -> o.year() != null && o.year() == year && o.month() != null && o.month() == month)
                .toList();
    }

    private SpikeDecision spikeDecision(int priorYears, double[] yearCounts, double[] yearAmounts,
            double histCount, double histAmount, double currentCount, double currentAmount) {
        double countStd = stddev(yearCounts, histCount);
        double amountStd = stddev(yearAmounts, histAmount);
        double countZ = zScore(priorYears, countStd, currentCount, histCount);
        double amountZ = zScore(priorYears, amountStd, currentAmount, histAmount);
        if (priorYears >= 2 && (countStd > 1e-9 || amountStd > 1e-9)) {
            return new SpikeDecision(currentCount > histCount && countZ >= 2.0, currentAmount > histAmount && amountZ >= 2.0, countZ, amountZ);
        }
        boolean volumeAlert = histCount > 0 && currentCount >= Math.max(histCount * 3, histCount + 5);
        boolean amountAlert = histAmount > 0 && currentAmount >= histAmount * 1.75;
        return new SpikeDecision(volumeAlert, amountAlert, volumeAlert ? Math.max(countZ, 3.0) : countZ, amountAlert ? Math.max(amountZ, 3.0) : amountZ);
    }

    private double zScore(int priorYears, double std, double current, double historical) {
        return priorYears >= 2 && std > 1e-9 ? (current - historical) / std : 0;
    }

    private double ratio(double current, double historical) {
        return historical > 0 ? current / historical : 0;
    }

    private static double mean(double[] values) {
        if (values == null || values.length == 0) return 0;
        double sum = 0;
        for (double v : values) sum += v;
        return sum / values.length;
    }

    private static double stddev(double[] values, double mean) {
        if (values == null || values.length < 2) return 0;
        double sum = 0;
        for (double v : values) sum += (v - mean) * (v - mean);
        return Math.sqrt(sum / (values.length - 1));
    }
}
