package com.anomaly.detection.budget.service.shared;

import com.anomaly.detection.budget.dto.BudgetConsumptionSourceDTO;
import com.anomaly.detection.budget.service.core.BudgetConsumptionData;
import com.anomaly.detection.budget.service.preview.BudgetPreviewService;
import com.anomaly.detection.series.entity.Series;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.time.Month;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

import static com.anomaly.detection.common.util.NumberUtil.round2;

@Service
public class BudgetForecaster {

    private static final String KEY_MONTH = "month";
    private static final String KEY_FORECAST = "forecast";

    private static final String KIND_COMMANDE = BudgetPreviewService.KIND_COMMANDE;
    private static final String KIND_FACTURE = BudgetPreviewService.KIND_FACTURE;
    private static final String KIND_FACTURE_EN_COURS = BudgetPreviewService.KIND_FACTURE_EN_COURS;

    private final ObjectMapper objectMapper;

    private record ForecastValues(Double engage, Double liquide) {}

    private static final class BurnData {
        private final double[] actualEngage = new double[12];
        private final double[] actualLiquide = new double[12];
        private final double[] actualFactureEnCours = new double[12];
        private final TreeMap<YearMonth, Double> aggregate = new TreeMap<>();

        private double[] actualEngage() { return actualEngage; }
        private double[] actualLiquide() { return actualLiquide; }
        private double[] actualFactureEnCours() { return actualFactureEnCours; }
        private TreeMap<YearMonth, Double> aggregate() { return aggregate; }
    }

    private static final class MonthlyForecastContext {
        private TreeMap<YearMonth, Double> aggEngage;
        private TreeMap<YearMonth, Double> aggLiquide;
        private TreeMap<YearMonth, Double> aggFactureEnCours;
        private double[] wEngage;
        private double[] wLiquide;
        private LocalDate periodStart;
        private LocalDate periodEnd;
        private LocalDate today;
        private double totalAllocated;
        private double consEngage;
        private double consLiquide;
    }

    private static final class BurnForecastContext {
        private final LocalDate periodStart;
        private final LocalDate periodEnd;
        private final LocalDate today;
        private final double consumedToToday;
        private final double[] weights;

        private BurnForecastContext(LocalDate periodStart, LocalDate periodEnd, LocalDate today,
                double consumedToToday, double[] weights) {
            this.periodStart = periodStart;
            this.periodEnd = periodEnd;
            this.today = today;
            this.consumedToToday = consumedToToday;
            this.weights = weights;
        }
    }

    private static final class ForecastCursor {
        private double prevCumEngage;
        private double prevCumLiquide;
        private double cumEngage;
        private double cumLiquide;
        private double cumFactureEnCours;

        private ForecastCursor(double prevCumEngage, double prevCumLiquide) {
            this.prevCumEngage = prevCumEngage;
            this.prevCumLiquide = prevCumLiquide;
        }
    }

    public BudgetForecaster(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public double[] expectedMonthly(double[] weights) {
        if (weights != null) return weights.clone();
        return null;
    }

    public List<Map<String, Object>> monthlyAnalysis(NavigableMap<YearMonth, Double> months, double[] expected,
            LocalDate periodStart, LocalDate today, int tolPct) {
        List<Map<String, Object>> out = new ArrayList<>();
        YearMonth first = YearMonth.from(periodStart);
        YearMonth nowYm = YearMonth.from(today);
        for (int i = 0; i < 12; i++) {
            YearMonth ym = first.plusMonths(i);
            out.add(monthlyAnalysisRow(months, expected, tolPct, nowYm, ym));
        }
        return out;
    }

    private Map<String, Object> monthlyAnalysisRow(NavigableMap<YearMonth, Double> months, double[] expected,
            int tolPct, YearMonth nowYm, YearMonth ym) {
        double actual = months.getOrDefault(ym, 0d);
        Double exp = expected != null ? expected[ym.getMonthValue() - 1] : null;
        Map<String, Object> b = new LinkedHashMap<>();
        b.put(KEY_MONTH, ym.getMonthValue());
        b.put("year", ym.getYear());
        b.put("actual", round2(actual));
        b.put("expected", exp != null ? round2(exp) : null);
        b.put("deviation", exp != null ? round2(actual - exp) : null);
        b.put("deviationPct", exp != null && exp > 0 ? round2((actual - exp) / exp * 100) : null);
        b.put("status", monthlyStatus(ym, nowYm, actual, exp, tolPct));
        return b;
    }

    private String monthlyStatus(YearMonth ym, YearMonth nowYm, double actual, Double exp, int tolPct) {
        if (ym.isAfter(nowYm)) return "UPCOMING";
        if (ym.equals(nowYm)) return "IN_PROGRESS";
        if (exp == null) return "NO_BASELINE";
        if (actual > exp * (1 + tolPct / 100.0)) return "CRITICAL";
        if (actual < exp * (1 - tolPct / 100.0)) return "UNDER_CONSUMPTION";
        return "NORMAL";
    }

    public List<Map<String, Object>> historyMatrix(NavigableMap<YearMonth, Double> months,
            LocalDate periodStart, java.util.Set<Integer> ignoredYears) {
        List<Map<String, Object>> out = new ArrayList<>();
        boolean shifted = !Month.JANUARY.equals(periodStart.getMonth());
        for (int back = 4; back >= 1; back--) {
            LocalDate start = periodStart.minusYears(back);
            YearMonth first = YearMonth.from(start);
            List<Double> values = new ArrayList<>();
            boolean any = false;
            for (int i = 0; i < 12; i++) {
                Double v = months.get(first.plusMonths(i));
                values.add(v != null ? round2(v) : 0d);
                if (v != null) any = true;
            }
            if (!any) continue;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("label", shifted
                    ? start.getYear() + "–" + String.format("%02d", (start.getYear() + 1) % 100)
                    : String.valueOf(start.getYear()));
            row.put("startYear", start.getYear());
            row.put("ignored", ignoredYears.contains(start.getYear()));
            row.put("values", values);
            out.add(row);
        }
        return out;
    }

    public List<Map<String, Object>> buildMonthlyForecast(Map<String, BudgetConsumptionData> consumption,
            LocalDate periodStart, LocalDate periodEnd, java.util.Set<Integer> ignoredYears,
            double totalAllocated, LocalDate today) {
        YearMonth first = YearMonth.from(periodStart);
        LocalDate consumedRef = today.isBefore(periodStart) ? periodStart : today;

        Map<String, TreeMap<YearMonth, Double>> aggByKind = aggregateByKind(consumption);
        TreeMap<YearMonth, Double> aggEngage = aggByKind.getOrDefault(KIND_COMMANDE, new TreeMap<>());
        TreeMap<YearMonth, Double> aggLiquide = aggByKind.getOrDefault(KIND_FACTURE, new TreeMap<>());
        TreeMap<YearMonth, Double> aggFactureEnCours = aggByKind.getOrDefault(KIND_FACTURE_EN_COURS, new TreeMap<>());
        double[] wEngage = historyWeights(aggEngage, periodStart, ignoredYears, null);
        double[] wLiquide = historyWeights(aggLiquide, periodStart, ignoredYears, null);
        double consEngage = sumRange(aggEngage, first, YearMonth.from(consumedRef));
        double consLiquide = sumRange(aggLiquide, first, YearMonth.from(consumedRef));

        MonthlyForecastContext context = new MonthlyForecastContext();
        context.aggEngage = aggEngage;
        context.aggLiquide = aggLiquide;
        context.aggFactureEnCours = aggFactureEnCours;
        context.wEngage = wEngage;
        context.wLiquide = wLiquide;
        context.periodStart = periodStart;
        context.periodEnd = periodEnd;
        context.today = today;
        context.totalAllocated = totalAllocated;
        context.consEngage = consEngage;
        context.consLiquide = consLiquide;
        List<Map<String, Object>> out = new ArrayList<>();
        ForecastCursor cursor = new ForecastCursor(consEngage, consLiquide);
        for (int i = 0; i < 12; i++) {
            YearMonth ym = first.plusMonths(i);
            out.add(monthlyForecastRow(context, cursor, ym));
        }
        return out;
    }

    private Map<String, TreeMap<YearMonth, Double>> aggregateByKind(Map<String, BudgetConsumptionData> consumption) {
        Map<String, TreeMap<YearMonth, Double>> aggByKind = new LinkedHashMap<>();
        for (Map.Entry<String, BudgetConsumptionData> e : consumption.entrySet()) {
            aggByKind.put(e.getKey(), aggregateMonths(e.getValue()));
        }
        return aggByKind;
    }

    private TreeMap<YearMonth, Double> aggregateMonths(BudgetConsumptionData data) {
        TreeMap<YearMonth, Double> agg = new TreeMap<>();
        for (TreeMap<YearMonth, Double> m : data.months.values()) {
            for (Map.Entry<YearMonth, Double> me : m.entrySet()) agg.merge(me.getKey(), me.getValue(), Double::sum);
        }
        return agg;
    }

    private Map<String, Object> monthlyForecastRow(MonthlyForecastContext context, ForecastCursor cursor, YearMonth ym) {
        double actualEngage = context.aggEngage.getOrDefault(ym, 0d);
        double actualLiquide = context.aggLiquide.getOrDefault(ym, 0d);
        double actualFactureEnCours = context.aggFactureEnCours.getOrDefault(ym, 0d);
        ForecastValues forecast = forecastValues(context, cursor, ym);
        cursor.cumEngage += actualEngage + (forecast.engage() != null ? forecast.engage() : 0);
        cursor.cumLiquide += actualLiquide + (forecast.liquide() != null ? forecast.liquide() : 0);
        cursor.cumFactureEnCours += actualFactureEnCours;

        Map<String, Object> row = new LinkedHashMap<>();
        row.put(KEY_MONTH, ym.getMonthValue());
        row.put("year", ym.getYear());
        row.put("actualEngage", round2(actualEngage));
        row.put("actualLiquide", round2(actualLiquide));
        row.put("actualFactureEnCours", round2(actualFactureEnCours));
        row.put("expectedEngage", context.wEngage != null ? round2(context.wEngage[ym.getMonthValue() - 1]) : null);
        row.put("expectedLiquide", context.wLiquide != null ? round2(context.wLiquide[ym.getMonthValue() - 1]) : null);
        row.put("forecastEngage", forecast.engage());
        row.put("forecastLiquide", forecast.liquide());
        row.put("cumulativeRemaining", round2(context.totalAllocated - cursor.cumLiquide));
        row.put("cumulativeProjected", round2(context.totalAllocated - cursor.cumEngage - cursor.cumLiquide - cursor.cumFactureEnCours));
        return row;
    }

    private ForecastValues forecastValues(MonthlyForecastContext context, ForecastCursor cursor, YearMonth ym) {
        LocalDate endOfMonth = ym.atEndOfMonth();
        if (!endOfMonth.isAfter(context.today) || endOfMonth.isAfter(context.periodEnd)) return new ForecastValues(null, null);
        double cumE = project(context.consEngage, context.wEngage, context.periodStart, context.today, endOfMonth);
        Double forecastEngage = round2(Math.max(0, cumE - cursor.prevCumEngage));
        cursor.prevCumEngage = cumE;
        double cumL = project(context.consLiquide, context.wLiquide, context.periodStart, context.today, endOfMonth);
        Double forecastLiquide = round2(Math.max(0, cumL - cursor.prevCumLiquide));
        cursor.prevCumLiquide = cumL;
        return new ForecastValues(forecastEngage, forecastLiquide);
    }

    public List<Map<String, Object>> buildMonthlyBurn(Map<String, BudgetConsumptionData> consumption,
            LocalDate periodStart, LocalDate periodEnd, LocalDate today, java.util.Set<Integer> ignoredYears) {
        YearMonth first = YearMonth.from(periodStart);
        BurnData burnData = collectBurnData(consumption, first);
        double consumedToToday = sumRange(burnData.aggregate(), first,
                YearMonth.from(today.isBefore(periodStart) ? periodStart : today));
        double[] weights = historyWeights(burnData.aggregate(), periodStart, ignoredYears, null);
        BurnForecastContext context = new BurnForecastContext(periodStart, periodEnd, today, consumedToToday, weights);

        List<Map<String, Object>> out = new ArrayList<>();
        double prevCum = consumedToToday;
        for (int i = 0; i < 12; i++) {
            YearMonth ym = first.plusMonths(i);
            Map<String, Object> row = burnRow(burnData, i, ym, context, prevCum);
            prevCum = nextPreviousCumulative(row, prevCum, context, ym.atEndOfMonth());
            out.add(row);
        }
        return out;
    }

    private BurnData collectBurnData(Map<String, BudgetConsumptionData> consumption, YearMonth first) {
        BurnData burnData = new BurnData();
        for (Map.Entry<String, BudgetConsumptionData> e : consumption.entrySet()) {
            for (TreeMap<YearMonth, Double> months : e.getValue().months.values()) {
                addBurnMonths(burnData, e.getKey(), months, first);
            }
        }
        return burnData;
    }

    private void addBurnMonths(BurnData burnData, String kind, TreeMap<YearMonth, Double> months, YearMonth first) {
        boolean isEngage = KIND_COMMANDE.equals(kind);
        boolean isFactureEnCours = KIND_FACTURE_EN_COURS.equals(kind);
        for (Map.Entry<YearMonth, Double> me : months.entrySet()) {
            burnData.aggregate().merge(me.getKey(), me.getValue(), Double::sum);
            addBurnValue(burnData, isEngage, isFactureEnCours, first, me);
        }
    }

    private void addBurnValue(BurnData burnData, boolean isEngage, boolean isFactureEnCours,
            YearMonth first, Map.Entry<YearMonth, Double> me) {
        long offset = ChronoUnit.MONTHS.between(first, me.getKey());
        if (offset < 0 || offset >= 12) return;
        if (isEngage) burnData.actualEngage()[(int) offset] += me.getValue();
        else if (isFactureEnCours) burnData.actualFactureEnCours()[(int) offset] += me.getValue();
        else burnData.actualLiquide()[(int) offset] += me.getValue();
    }

    private Map<String, Object> burnRow(BurnData burnData, int index, YearMonth ym, BurnForecastContext context, double prevCum) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put(KEY_MONTH, ym.getMonthValue());
        row.put("year", ym.getYear());
        row.put("actualEngage", round2(burnData.actualEngage()[index]));
        row.put("actualLiquide", round2(burnData.actualLiquide()[index]));
        row.put("actualFactureEnCours", round2(burnData.actualFactureEnCours()[index]));
        LocalDate endOfMonth = ym.atEndOfMonth();
        if (endOfMonth.isAfter(context.today) && !endOfMonth.isAfter(context.periodEnd)) {
            double cum = project(context.consumedToToday, context.weights, context.periodStart, context.today, endOfMonth);
            row.put(KEY_FORECAST, round2(Math.max(0, cum - prevCum)));
        } else {
            row.put(KEY_FORECAST, null);
        }
        return row;
    }

    private double nextPreviousCumulative(Map<String, Object> row, double prevCum,
            BurnForecastContext context, LocalDate endOfMonth) {
        if (row.get(KEY_FORECAST) == null) return prevCum;
        return project(context.consumedToToday, context.weights, context.periodStart, context.today, endOfMonth);
    }

    public String estimateReachDate(ReachDateRequest request) {
        if (request.allocated <= 0 || request.sources.isEmpty()) return null;
        BudgetConsumptionData invoiceData = request.consumption.getOrDefault(KIND_FACTURE, new BudgetConsumptionData());
        BudgetConsumptionData orderData = request.consumption.getOrDefault(KIND_COMMANDE, new BudgetConsumptionData());
        BudgetConsumptionData pendingInvoiceData = request.consumption.getOrDefault(KIND_FACTURE_EN_COURS, new BudgetConsumptionData());
        TreeMap<YearMonth, Double> invoiceMonths = invoiceData.months.getOrDefault(request.key, new TreeMap<>());
        TreeMap<YearMonth, Double> orderMonths = orderData.months.getOrDefault(request.key, new TreeMap<>());
        TreeMap<YearMonth, Double> pendingInvoiceMonths = pendingInvoiceData.months.getOrDefault(request.key, new TreeMap<>());
        LocalDate consumedRef = request.today.isBefore(request.periodStart) ? request.periodStart : request.today;
        double currentEngage = sumRange(orderMonths, YearMonth.from(request.periodStart), YearMonth.from(consumedRef));
        double currentFactureEnCours = sumRange(pendingInvoiceMonths, YearMonth.from(request.periodStart), YearMonth.from(consumedRef));
        java.util.function.ToDoubleFunction<LocalDate> at = date -> {
            if (!date.isAfter(request.today)) {
                double liquide = sumRange(invoiceMonths, YearMonth.from(request.periodStart), YearMonth.from(date));
                double engage = sumRange(orderMonths, YearMonth.from(request.periodStart), YearMonth.from(date));
                double factureEnCours = sumRange(pendingInvoiceMonths, YearMonth.from(request.periodStart), YearMonth.from(date));
                return liquide + engage + factureEnCours;
            }
            double liquide = sumRange(invoiceMonths, YearMonth.from(request.periodStart), YearMonth.from(consumedRef));
            return projectRobust(invoiceMonths, liquide, request.periodStart, request.today, date)[0]
                    + currentEngage
                    + currentFactureEnCours;
        };
        if (at.applyAsDouble(request.periodEnd) < request.allocated) return null;
        LocalDate lo = request.today.isBefore(request.periodStart) ? request.periodStart : request.today;
        if (lo.isAfter(request.periodEnd)) return null;
        if (at.applyAsDouble(lo) >= request.allocated) return lo.toString();
        LocalDate hi = request.periodEnd;
        while (ChronoUnit.DAYS.between(lo, hi) > 1) {
            LocalDate mid = lo.plusDays(ChronoUnit.DAYS.between(lo, hi) / 2);
            if (at.applyAsDouble(mid) >= request.allocated) hi = mid;
            else lo = mid;
        }
        return hi.toString();
    }

    public static final class ReachDateRequest {
        private double allocated;
        private List<BudgetConsumptionSourceDTO> sources;
        private Map<String, BudgetConsumptionData> consumption;
        private String key;
        private LocalDate periodStart;
        private LocalDate today;
        private LocalDate periodEnd;

        public ReachDateRequest allocated(double allocated) { this.allocated = allocated; return this; }
        public ReachDateRequest sources(List<BudgetConsumptionSourceDTO> sources) { this.sources = sources; return this; }
        public ReachDateRequest consumption(Map<String, BudgetConsumptionData> consumption) { this.consumption = consumption; return this; }
        public ReachDateRequest key(String key) { this.key = key; return this; }
        public ReachDateRequest periodStart(LocalDate periodStart) { this.periodStart = periodStart; return this; }
        public ReachDateRequest today(LocalDate today) { this.today = today; return this; }
        public ReachDateRequest periodEnd(LocalDate periodEnd) { this.periodEnd = periodEnd; return this; }
    }

    public double project(double consumed, double[] weights, LocalDate periodStart, LocalDate today, LocalDate target) {
        long daysElapsed = ChronoUnit.DAYS.between(periodStart, today) + 1;
        long daysToTarget = ChronoUnit.DAYS.between(periodStart, target) + 1;
        if (daysElapsed <= 0) return consumed;
        if (weights != null) {
            double elapsedW = weightUpTo(weights, periodStart, today);
            double targetW = weightUpTo(weights, periodStart, target);
            if (elapsedW > 0.0001) return consumed / elapsedW * targetW;
        }
        return consumed / daysElapsed * daysToTarget;
    }

    public double[] projectRobust(NavigableMap<YearMonth, Double> months, double consumed,
            LocalDate periodStart, LocalDate today, LocalDate target) {
        List<Double> vals = new ArrayList<>();
        YearMonth s = YearMonth.from(periodStart);
        YearMonth e = YearMonth.from(today);
        for (YearMonth m = s; !m.isAfter(e); m = m.plusMonths(1)) vals.add(months.getOrDefault(m, 0d));
        int monthsElapsed = Math.max(1, vals.size());
        double median = medianOf(vals);
        double cleanToDate = median * monthsElapsed;
        double anomalyImpact = Math.max(0, round2(consumed - cleanToDate));
        if (!target.isAfter(today)) return new double[]{ round2(consumed), anomalyImpact };
        long daysElapsed = ChronoUnit.DAYS.between(periodStart, today) + 1;
        long daysFuture = ChronoUnit.DAYS.between(today, target);
        double futureNormal = (daysElapsed > 0 && daysFuture > 0) ? (cleanToDate / daysElapsed) * daysFuture : 0;
        return new double[]{ round2(consumed + Math.max(0, futureNormal)), anomalyImpact };
    }

    public double medianOf(List<Double> v) {
        if (v == null || v.isEmpty()) return 0;
        List<Double> sorted = new ArrayList<>(v);
        sorted.sort(Double::compareTo);
        int n = sorted.size();
        return n % 2 == 1 ? sorted.get(n / 2) : (sorted.get(n / 2 - 1) + sorted.get(n / 2)) / 2.0;
    }

    public double weightUpTo(double[] w, LocalDate periodStart, LocalDate until) {
        double sum = 0;
        YearMonth start = YearMonth.from(periodStart);
        YearMonth end = YearMonth.from(until);
        for (YearMonth m = start; !m.isAfter(end); m = m.plusMonths(1)) {
            double monthW = w[m.getMonthValue() - 1];
            if (m.equals(end)) monthW *= (double) until.getDayOfMonth() / until.lengthOfMonth();
            sum += monthW;
        }
        return sum;
    }

    public double[] historyWeights(NavigableMap<YearMonth, Double> months, LocalDate periodStart,
            java.util.Set<Integer> ignoredYears, java.util.Set<Integer> usedYears) {
        if (months == null || months.isEmpty()) return null;
        double[] sums = new double[12];
        int[] counts = new int[12];
        YearMonth limit = YearMonth.from(periodStart);
        int distinct = 0;
        for (Map.Entry<YearMonth, Double> e : months.entrySet()) {
            if (skipHistoryWeight(e.getKey(), limit, ignoredYears)) continue;
            int idx = e.getKey().getMonthValue() - 1;
            sums[idx] += e.getValue();
            counts[idx]++;
            distinct++;
            if (usedYears != null) usedYears.add(e.getKey().getYear());
        }
        if (distinct < 3) {
            if (usedYears != null) usedYears.clear();
            return null;
        }
        double[] w = new double[12];
        double total = 0;
        for (int i = 0; i < 12; i++) {
            w[i] = counts[i] > 0 ? sums[i] / counts[i] : 0;
            total += w[i];
        }
        return total > 0 ? w : null;
    }

    private boolean skipHistoryWeight(YearMonth month, YearMonth limit, java.util.Set<Integer> ignoredYears) {
        return !month.isBefore(limit) || (ignoredYears != null && ignoredYears.contains(month.getYear()));
    }

    public double[] seriesWeights(List<Series> connectorSeries, String key) {
        if (missingSeriesWeightInput(connectorSeries, key)) return null;
        List<String> parts = BudgetKeys.values(key);
        String first = !parts.isEmpty() ? parts.get(0) : null;
        String second = parts.size() > 1 ? parts.get(1) : null;
        if (first == null || first.isBlank()) return null;
        return seriesWeightsFor(connectorSeries, first, second);
    }

    private boolean missingSeriesWeightInput(List<Series> connectorSeries, String key) {
        return connectorSeries == null || connectorSeries.isEmpty() || "GLOBAL".equals(key);
    }

    private double[] seriesWeightsFor(List<Series> connectorSeries, String first, String second) {
        Series groupKeyOnly = null;
        for (Series s : connectorSeries) {
            if (!seasonalCandidate(s, first)) continue;
            double[] exactWeights = exactLabelWeights(s, second);
            if (exactWeights != null) return exactWeights;
            groupKeyOnly = groupKeyOnlyFallback(groupKeyOnly, s);
        }
        return groupKeyOnly != null ? parseWeights(groupKeyOnly.getMonthlyMu()) : null;
    }

    private double[] exactLabelWeights(Series series, String second) {
        return labelMatches(series, second) ? parseWeights(series.getMonthlyMu()) : null;
    }

    private Series groupKeyOnlyFallback(Series current, Series candidate) {
        return current == null && labelEmpty(candidate) ? candidate : current;
    }

    private boolean seasonalCandidate(Series series, String first) {
        return Boolean.TRUE.equals(series.getUseSeasonality())
                && series.getGroupKey() != null
                && series.getGroupKey().equalsIgnoreCase(first)
                && series.getMonthlyMu() != null
                && !series.getMonthlyMu().isBlank();
    }

    private boolean labelMatches(Series series, String second) {
        return second != null && series.getGroupLabel() != null && series.getGroupLabel().equalsIgnoreCase(second);
    }

    private boolean labelEmpty(Series series) {
        return series.getGroupLabel() == null || series.getGroupLabel().isBlank();
    }

    private double[] parseWeights(String monthlyMuJson) {
        try {
            double[] w = objectMapper.readValue(monthlyMuJson, double[].class);
            if (w != null && w.length == 12) {
                double total = 0;
                for (double v : w) total += Math.max(0, v);
                if (total > 0) return w;
            }
        } catch (Exception _) { /* malformed weights JSON; caller falls back to null */ }
        return null;
    }

    public double sumRange(NavigableMap<YearMonth, Double> months, YearMonth from, YearMonth to) {
        if (months == null || months.isEmpty() || from.isAfter(to)) return 0;
        double sum = 0;
        for (Map.Entry<YearMonth, Double> e : months.subMap(from, true, to, true).entrySet()) sum += e.getValue();
        return sum;
    }

}
