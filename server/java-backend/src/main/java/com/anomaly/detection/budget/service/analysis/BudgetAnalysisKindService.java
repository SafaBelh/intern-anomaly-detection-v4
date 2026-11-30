package com.anomaly.detection.budget.service.analysis;

import com.anomaly.detection.budget.dto.BudgetTemplateDTO;
import com.anomaly.detection.budget.service.core.BudgetConsumptionData;
import com.anomaly.detection.budget.service.shared.BudgetForecaster;
import com.anomaly.detection.budget.service.shared.BudgetFormat;
import com.anomaly.detection.budget.service.preview.BudgetPreviewContext;
import com.anomaly.detection.budget.service.preview.BudgetPreviewService;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static com.anomaly.detection.common.util.NumberUtil.round2;

@Service
public class BudgetAnalysisKindService {

    private final BudgetForecaster budgetForecaster;
    private final BudgetFormat budgetFormat;

    public BudgetAnalysisKindService(BudgetForecaster budgetForecaster,
                                     BudgetFormat budgetFormat) {
        this.budgetForecaster = budgetForecaster;
        this.budgetFormat = budgetFormat;
    }

    private static final class SeasonalityData {
        double[] weights;
        double[] expected;
        String source = "none";
        java.util.Set<Integer> usedYears = new java.util.TreeSet<>();
        boolean realBaseline;
    }

    private static final class PaceData {
        double expectedToDate;
        Double ratio;
        String status;
        String message;
    }

    private static final class ProjectionData {
        double atTarget;
        double atFiscalEnd;
        double anomalyImpact;
    }

    Map<String, Object> kindAnalysis(String kind, String key, BudgetPreviewContext ctx,
            BudgetTemplateDTO cfg, int tolPct, LocalDate today) {
        BudgetConsumptionData sd = ctx.getConsumption().getOrDefault(kind, new BudgetConsumptionData());
        TreeMap<YearMonth, Double> months = sd.months.getOrDefault(key, new TreeMap<>());
        double totalInPeriod = budgetForecaster.sumRange(months, YearMonth.from(ctx.getPeriodStart()), YearMonth.from(ctx.getConsumedUntil()));

        SeasonalityData seasonality = seasonality(months, ctx, cfg);
        PaceData pace = pace(kind, totalInPeriod, seasonality, ctx, tolPct);
        ProjectionData projection = projection(kind, months, totalInPeriod, ctx, today);
        List<Map<String, Object>> impactDocs = impactDocs(sd, key, months, ctx, projection.anomalyImpact, tolPct);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("totalInPeriod", round2(totalInPeriod));
        out.put("seasonalitySource", seasonality.source);
        out.put("historicalYearsUsed", new ArrayList<>(seasonality.usedYears));
        out.put("ignoredYears", new ArrayList<>(ctx.getIgnoredYears()));
        out.put("monthly", budgetForecaster.monthlyAnalysis(months, seasonality.expected, ctx.getPeriodStart(), today, tolPct));
        out.put("history", budgetForecaster.historyMatrix(months, ctx.getPeriodStart(), ctx.getIgnoredYears()));
        out.put("expectedToDate", round2(pace.expectedToDate));
        out.put("paceRatio", pace.ratio != null ? round2(pace.ratio) : null);
        out.put("paceStatus", pace.status);
        out.put("paceMessage", pace.message);
        out.put("projectedAtTarget", round2(projection.atTarget));
        out.put("projectedAtFiscalEnd", round2(projection.atFiscalEnd));
        out.put("anomalyImpact", round2(projection.anomalyImpact));
        out.put("anomalyImpactDocs", impactDocs);
        out.put("details", sd.details.getOrDefault(key, List.of()));
        return out;
    }

    private SeasonalityData seasonality(TreeMap<YearMonth, Double> months, BudgetPreviewContext ctx, BudgetTemplateDTO cfg) {
        SeasonalityData data = new SeasonalityData();
        String mode = cfg.getForecast() != null ? String.valueOf(cfg.getForecast().getSeasonalityMode()) : "HISTORY";
        if (!"LINEAR_FALLBACK".equalsIgnoreCase(mode)) {
            data.weights = budgetForecaster.historyWeights(months, ctx.getPeriodStart(), ctx.getIgnoredYears(), data.usedYears);
            if (data.weights != null) data.source = "history";
        }
        data.expected = budgetForecaster.expectedMonthly(data.weights);
        data.realBaseline = data.weights != null;
        return data;
    }

    private PaceData pace(String kind, double totalInPeriod, SeasonalityData seasonality,
            BudgetPreviewContext ctx, int tolPct) {
        PaceData pace = new PaceData();
        pace.expectedToDate = expectedToDate(seasonality.expected, ctx);
        pace.ratio = seasonality.realBaseline && pace.expectedToDate > 0.0001 ? totalInPeriod / pace.expectedToDate : null;
        if (pace.ratio == null) {
            pace.status = "insuffisant";
            pace.message = "Historique insuffisant — comparaison réel vs attendu non disponible.";
        } else if (pace.ratio > 1 + tolPct / 100.0) {
            pace.status = "anormal";
            pace.message = abnormalPaceMessage(kind, totalInPeriod, pace.expectedToDate, ctx, pace.ratio);
        } else {
            pace.status = "normal";
            pace.message = "Rythme conforme à l'historique.";
        }
        return pace;
    }

    private double expectedToDate(double[] expected, BudgetPreviewContext ctx) {
        double total = 0;
        if (expected == null) return total;
        YearMonth start = YearMonth.from(ctx.getPeriodStart());
        YearMonth nowYm = YearMonth.from(ctx.getConsumedUntil());
        for (YearMonth m = start; !m.isAfter(nowYm); m = m.plusMonths(1)) {
            double v = expected[m.getMonthValue() - 1];
            if (m.equals(nowYm)) v *= (double) ctx.getConsumedUntil().getDayOfMonth() / ctx.getConsumedUntil().lengthOfMonth();
            total += v;
        }
        return total;
    }

    private String abnormalPaceMessage(String kind, double totalInPeriod, double expectedToDate,
            BudgetPreviewContext ctx, Double paceRatio) {
        return "Rythme anormal : " + budgetFormat.frAmount(totalInPeriod) + " " + verb(kind) + " à fin "
                + ctx.getConsumedUntil().getMonth().getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.FRANCE)
                + " vs " + budgetFormat.frAmount(expectedToDate) + " attendus (+" + Math.round((paceRatio - 1) * 100) + " %).";
    }

    private String verb(String kind) {
        if (BudgetPreviewService.KIND_COMMANDE.equals(kind)) return "engagés";
        if (BudgetPreviewService.KIND_COMMANDE_CLOSED.equals(kind)) return "livrés";
        if (BudgetPreviewService.KIND_FACTURE_EN_COURS.equals(kind)) return "en cours";
        return "liquidés";
    }

    private ProjectionData projection(String kind, TreeMap<YearMonth, Double> months, double totalInPeriod,
            BudgetPreviewContext ctx, LocalDate today) {
        ProjectionData projection = new ProjectionData();
        boolean pendingInvoices = BudgetPreviewService.KIND_FACTURE_EN_COURS.equals(kind);
        double[] robustTarget = pendingInvoices ? new double[] { totalInPeriod, 0d }
                : budgetForecaster.projectRobust(months, totalInPeriod, ctx.getPeriodStart(), today, ctx.getTarget());
        projection.atTarget = projectedAtTarget(pendingInvoices, months, totalInPeriod, robustTarget, ctx, today);
        projection.anomalyImpact = robustTarget[1];
        projection.atFiscalEnd = projectedAtFiscalEnd(pendingInvoices, months, totalInPeriod, ctx, today);
        return projection;
    }

    private double projectedAtTarget(boolean pendingInvoices, TreeMap<YearMonth, Double> months, double totalInPeriod,
            double[] robustTarget, BudgetPreviewContext ctx, LocalDate today) {
        if (pendingInvoices) return totalInPeriod;
        if (!ctx.getTarget().isAfter(today)) {
            return budgetForecaster.sumRange(months, YearMonth.from(ctx.getPeriodStart()), YearMonth.from(ctx.getTarget()));
        }
        return robustTarget[0];
    }

    private double projectedAtFiscalEnd(boolean pendingInvoices, TreeMap<YearMonth, Double> months, double totalInPeriod,
            BudgetPreviewContext ctx, LocalDate today) {
        if (pendingInvoices) return totalInPeriod;
        if (ctx.getPeriodEnd().isAfter(today)) {
            return budgetForecaster.projectRobust(months, totalInPeriod, ctx.getPeriodStart(), today, ctx.getPeriodEnd())[0];
        }
        return budgetForecaster.sumRange(months, YearMonth.from(ctx.getPeriodStart()), YearMonth.from(ctx.getPeriodEnd()));
    }

    private List<Map<String, Object>> impactDocs(BudgetConsumptionData sd, String key, TreeMap<YearMonth, Double> months,
            BudgetPreviewContext ctx, double anomalyImpact, int tolPct) {
        List<Map<String, Object>> impactDocs = new ArrayList<>();
        if (anomalyImpact <= 0) return impactDocs;
        double median = budgetForecaster.medianOf(consumedValues(months, ctx));
        for (Map<String, Object> d : sd.details.getOrDefault(key, List.of())) {
            double amt = d.get("amount") instanceof Number n ? n.doubleValue() : 0;
            if (median > 0 && amt > median * (1 + tolPct / 100.0)) impactDocs.add(d);
        }
        return impactDocs;
    }

    private List<Double> consumedValues(TreeMap<YearMonth, Double> months, BudgetPreviewContext ctx) {
        List<Double> vals = new ArrayList<>();
        YearMonth ps = YearMonth.from(ctx.getPeriodStart());
        YearMonth nm = YearMonth.from(ctx.getConsumedUntil());
        for (YearMonth m = ps; !m.isAfter(nm); m = m.plusMonths(1)) vals.add(months.getOrDefault(m, 0d));
        return vals;
    }
}
