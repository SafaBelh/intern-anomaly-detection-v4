package com.anomaly.detection.budget.service.analysis;

import com.anomaly.detection.budget.dto.BudgetTemplateDTO;
import com.anomaly.detection.budget.service.shared.BudgetForecaster;
import com.anomaly.detection.budget.service.shared.BudgetFormat;
import com.anomaly.detection.budget.service.shared.BudgetFormulaEvaluator;
import com.anomaly.detection.budget.service.shared.BudgetKeys;
import com.anomaly.detection.budget.service.preview.BudgetPreviewContext;
import com.anomaly.detection.budget.service.preview.BudgetPreviewService;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.anomaly.detection.common.util.NumberUtil.round2;

@Service
public class BudgetAnalysisCalculator {

    private final BudgetForecaster budgetForecaster;
    private final BudgetFormulaEvaluator budgetFormulaEvaluator;
    private final BudgetFormat budgetFormat;
    private final BudgetAnalysisKindService kindService;
    private final BudgetGroupBreakdownService groupBreakdownService;

    // Response map field-names / status values, defined once (S1192).
    private static final String K_ALLOCATED = "allocated";
    private static final String K_TOTAL_IN_PERIOD = "totalInPeriod";
    private static final String K_PROJECTED_AT_TARGET = "projectedAtTarget";
    private static final String K_PROJECTED_AT_FISCAL_END = "projectedAtFiscalEnd";
    private static final String K_EXCEEDED = "exceeded";
    private static final String K_WARNING = "warning";
    private static final String K_FACTURE_EN_COURS = "factureEnCours";
    private static final String K_LIQUIDE = "liquide";
    private static final String K_ENGAGE_FERME = "engageFerme";
    private static final String K_CURRENCY = "currency";
    private static final String K_LABEL = "label";
    private static final String K_STATUS = "status";

    public BudgetAnalysisCalculator(BudgetForecaster budgetForecaster,
                                    BudgetFormulaEvaluator budgetFormulaEvaluator,
                                    BudgetFormat budgetFormat,
                                    BudgetAnalysisKindService kindService,
                                    BudgetGroupBreakdownService groupBreakdownService) {
        this.budgetForecaster = budgetForecaster;
        this.budgetFormulaEvaluator = budgetFormulaEvaluator;
        this.budgetFormat = budgetFormat;
        this.kindService = kindService;
        this.groupBreakdownService = groupBreakdownService;
    }

    private static final class AnalysisTotals {
        private final List<Map<String, Object>> pointers = new ArrayList<>();
        private double totAlloc;
        private double totEngage;
        private double totEngageFerme;
        private double totResteALiquider;
        private double totLiquide;
        private double totFactureEnCours;
        private double totRemaining;
        private double totDisponibleProjete;
        private double totProjExposure;
        private double totProjEngage;
        private double totProjLiquide;
        private double totProjFactureEnCours;
        private double totProjRemaining;
        private double totProjDisponible;
        private String globalReach;

        private void add(KeyAnalysis key) {
            totAlloc += key.allocated;
            totEngage += key.openEngage;
            totEngageFerme += key.engageFerme;
            totResteALiquider += key.resteALiquider;
            totLiquide += key.liquideTotal;
            totFactureEnCours += key.factureEnCours;
            totRemaining += key.remaining;
            totDisponibleProjete += key.disponibleProjete;
            totProjExposure += key.projExposureTarget;
            totProjEngage += key.projEngTarget;
            totProjLiquide += key.projLiqTarget;
            totProjFactureEnCours += key.projFactureEnCoursTarget;
            totProjRemaining += key.projRemaining;
            totProjDisponible += key.projDisponibleTarget;
            if (key.reach != null && (globalReach == null || key.reach.compareTo(globalReach) < 0)) globalReach = key.reach;
        }
    }

    private static final class KeyAnalysis {
        private String key;
        private Map<String, Object> budget;
        private double allocated;
        private Map<String, Object> engage;
        private Map<String, Object> liquide;
        private Map<String, Object> factureEnCoursAnalysis;
        private Map<String, Object> engageFermeAnalysis;
        private double engageFerme;
        private double openEngage;
        private double liquideTotal;
        private double factureEnCours;
        private double projEngTarget;
        private double projEngFermeTarget;
        private double projLiqTarget;
        private double projFactureEnCoursTarget;
        private double projEngEnd;
        private double projEngFermeEnd;
        private double projLiqEnd;
        private double projFactureEnCoursEnd;
        private double remaining;
        private double projRemaining;
        private double projRemainingEnd;
        private double resteALiquider;
        private double disponibleProjete;
        private double projExposureTarget;
        private double projExposureEnd;
        private double projDisponibleTarget;
        private double projDisponibleEnd;
        private double rate;
        private boolean depassementReel;
        private boolean depassementEngagement;
        private boolean depassementProjete;
        private boolean depassementProjeteFinExercice;
        private String currentStatus;
        private String forecastStatus;
        private String riskStatus;
        private String riskMessage;
        private String reach;
    }

    private static final class AnalysisRun {
        private BudgetTemplateDTO cfg;
        private BudgetPreviewContext ctx;
        private int tolPct;
        private int yellow;
        private List<String> warnings;
        private LocalDate today;
    }

    Map<String, Object> analysis(BudgetTemplateDTO cfg, BudgetPreviewContext ctx,
            List<String> warnings, LocalDate today) {
        Map<String, Object> out = new LinkedHashMap<>();
        int tolPct = cfg.getForecast() != null && cfg.getForecast().getAnalysisTolerancePct() != null
                ? Math.max(1, cfg.getForecast().getAnalysisTolerancePct()) : 25;
        int yellow = cfg.getAlertYellow() != null ? cfg.getAlertYellow() : 75;
        AnalysisRun run = analysisRun(cfg, ctx, warnings, today, tolPct, yellow);
        AnalysisTotals totals = new AnalysisTotals();

        for (String key : ctx.getAllKeys()) {
            processKey(totals, key, run);
        }

        List<Map<String, Object>> pointers = sortedPointers(totals.pointers);
        double totProjected = round2(totals.totProjExposure);
        double totDisponible = round2(totals.totDisponibleProjete);
        String totCurrentStatus = currentStatus(totals.totRemaining, totDisponible, totals.totAlloc, totals.totLiquide, yellow);
        String totForecastStatus = forecastStatus(totals.totAlloc, totProjected, yellow);
        putAnalysisHeader(out, ctx, tolPct, pointers);
        EquationInput equationInput = equationInput(totals, totDisponible);
        out.put("totals", totals(totalsInput(totals, equationInput, totProjected, totCurrentStatus, totForecastStatus)));
        out.put("equation", equation(equationInput));
        out.put("monthlyForecast", budgetForecaster.buildMonthlyForecast(
                ctx.getConsumption(), ctx.getPeriodStart(), ctx.getPeriodEnd(), ctx.getIgnoredYears(), totals.totAlloc, today));
        out.put("estimatedGlobalThresholdReachDate", totals.globalReach);
        out.put("ignoredYears", new ArrayList<>(ctx.getIgnoredYears()));
        out.put("warnings", warnings);
        return out;
    }

    private AnalysisRun analysisRun(BudgetTemplateDTO cfg, BudgetPreviewContext ctx, List<String> warnings,
            LocalDate today, int tolPct, int yellow) {
        AnalysisRun run = new AnalysisRun();
        run.cfg = cfg;
        run.ctx = ctx;
        run.warnings = warnings;
        run.today = today;
        run.tolPct = tolPct;
        run.yellow = yellow;
        return run;
    }

    private void processKey(AnalysisTotals totals, String key, AnalysisRun run) {
        KeyAnalysis keyAnalysis = keyAnalysis(key, run.cfg, run.ctx, run.tolPct, run.yellow, run.warnings, run.today);
        totals.add(keyAnalysis);
        totals.pointers.add(pointerRow(pointerRowInput(run.ctx, keyAnalysis)));
    }

    // All budget pointers, sorted by allocation desc — no cap (the UI scrolls them). Showing the
    // full set is intentional: users need to see every pointer, not a top-N sample.
    private List<Map<String, Object>> sortedPointers(List<Map<String, Object>> pointers) {
        pointers.sort((a, b) -> Double.compare(((Number) b.get(K_ALLOCATED)).doubleValue(), ((Number) a.get(K_ALLOCATED)).doubleValue()));
        return pointers;
    }

    private void putAnalysisHeader(Map<String, Object> out, BudgetPreviewContext ctx,
            int tolPct, List<Map<String, Object>> pointers) {
        out.put(K_STATUS, "ok");
        out.put("mode", ctx.isByAxes() ? "BY_AXES" : "GLOBAL");
        out.put("fiscalYear", ctx.getFiscalYear());
        out.put("periodStart", ctx.getPeriodStart().toString());
        out.put("periodEnd", ctx.getPeriodEnd().toString());
        out.put("targetDate", ctx.getTarget().toString());
        out.put("consumedUntil", ctx.getConsumedUntil().toString());
        out.put("fiscalPeriodSource", ctx.isErpFiscal() ? "ERP" : "MANUAL");
        out.put("analysisTolerancePct", tolPct);
        out.put("pointers", pointers);
    }

    private TotalsInput totalsInput(AnalysisTotals totals, EquationInput equationInput,
            double totProjected, String totCurrentStatus, String totForecastStatus) {
        TotalsInput totalsInput = new TotalsInput();
        totalsInput.equation = equationInput;
        totalsInput.totProjEngage = totals.totProjEngage;
        totalsInput.totProjLiquide = totals.totProjLiquide;
        totalsInput.totProjFactureEnCours = totals.totProjFactureEnCours;
        totalsInput.totProjRemaining = totals.totProjRemaining;
        totalsInput.totProjDisponible = totals.totProjDisponible;
        totalsInput.totProjected = totProjected;
        totalsInput.totCurrentStatus = totCurrentStatus;
        totalsInput.totForecastStatus = totForecastStatus;
        return totalsInput;
    }

    private EquationInput equationInput(AnalysisTotals totals, double totDisponible) {
        EquationInput equationInput = new EquationInput();
        equationInput.totAlloc = totals.totAlloc;
        equationInput.totEngage = totals.totEngage;
        equationInput.totEngageFerme = totals.totEngageFerme;
        equationInput.totResteALiquider = totals.totResteALiquider;
        equationInput.totLiquide = totals.totLiquide;
        equationInput.totFactureEnCours = totals.totFactureEnCours;
        equationInput.totRemaining = totals.totRemaining;
        equationInput.totDisponible = totDisponible;
        return equationInput;
    }

    private String currentStatus(double remaining, double disponible, double allocated, double liquide, int yellow) {
        if (remaining < 0 || disponible < 0) return K_EXCEEDED;
        if (allocated > 0 && liquide / allocated * 100 >= yellow) return K_WARNING;
        return "ok";
    }

    private String forecastStatus(double allocated, double projected, int yellow) {
        if (allocated > 0 && projected > allocated) return K_EXCEEDED;
        if (allocated > 0 && projected / allocated * 100 >= yellow) return K_WARNING;
        return "ok";
    }

    private KeyAnalysis keyAnalysis(String key, BudgetTemplateDTO cfg, BudgetPreviewContext ctx,
            int tolPct, int yellow, List<String> warnings, LocalDate today) {
        KeyAnalysis analysis = new KeyAnalysis();
        analysis.key = key;
        analysis.budget = ctx.getBudgetRows().get(key);
        analysis.allocated = analysis.budget != null ? ((Number) analysis.budget.getOrDefault(K_ALLOCATED, 0d)).doubleValue() : 0d;
        warnMissingBudget(key, analysis.budget, warnings);
        setKindAnalyses(analysis, cfg, ctx, tolPct, today);
        setBudgetMetrics(analysis, cfg, ctx);
        setStatuses(analysis, ctx, yellow, today);
        return analysis;
    }

    private void warnMissingBudget(String key, Map<String, Object> budget, List<String> warnings) {
        if (budget == null && !"GLOBAL".equals(key)) {
            warnings.add("Consommation sans ligne budgétaire correspondante : " + budgetFormat.displayKey(key));
        }
    }

    private void setKindAnalyses(KeyAnalysis analysis, BudgetTemplateDTO cfg, BudgetPreviewContext ctx, int tolPct, LocalDate today) {
        analysis.engage = kindService.kindAnalysis(BudgetPreviewService.KIND_COMMANDE, analysis.key, ctx, cfg, tolPct, today);
        analysis.liquide = kindService.kindAnalysis(BudgetPreviewService.KIND_FACTURE, analysis.key, ctx, cfg, tolPct, today);
        analysis.factureEnCoursAnalysis = kindService.kindAnalysis(BudgetPreviewService.KIND_FACTURE_EN_COURS, analysis.key, ctx, cfg, tolPct, today);
        analysis.engageFermeAnalysis = kindService.kindAnalysis(BudgetPreviewService.KIND_COMMANDE_CLOSED, analysis.key, ctx, cfg, tolPct, today);
        analysis.engageFerme = value(analysis.engageFermeAnalysis, K_TOTAL_IN_PERIOD);
        analysis.openEngage = value(analysis.engage, K_TOTAL_IN_PERIOD);
        analysis.liquideTotal = value(analysis.liquide, K_TOTAL_IN_PERIOD);
        analysis.factureEnCours = value(analysis.factureEnCoursAnalysis, K_TOTAL_IN_PERIOD);
        analysis.projEngTarget = value(analysis.engage, K_PROJECTED_AT_TARGET);
        analysis.projEngFermeTarget = value(analysis.engageFermeAnalysis, K_PROJECTED_AT_TARGET);
        analysis.projLiqTarget = value(analysis.liquide, K_PROJECTED_AT_TARGET);
        analysis.projFactureEnCoursTarget = value(analysis.factureEnCoursAnalysis, K_PROJECTED_AT_TARGET);
        analysis.projEngEnd = value(analysis.engage, K_PROJECTED_AT_FISCAL_END);
        analysis.projEngFermeEnd = value(analysis.engageFermeAnalysis, K_PROJECTED_AT_FISCAL_END);
        analysis.projLiqEnd = value(analysis.liquide, K_PROJECTED_AT_FISCAL_END);
        analysis.projFactureEnCoursEnd = value(analysis.factureEnCoursAnalysis, K_PROJECTED_AT_FISCAL_END);
    }

    private double value(Map<String, Object> map, String key) {
        return ((Number) map.get(key)).doubleValue();
    }

    private void setBudgetMetrics(KeyAnalysis analysis, BudgetTemplateDTO cfg, BudgetPreviewContext ctx) {
        Map<String, Double> consumedByKind = new LinkedHashMap<>();
        consumedByKind.put(BudgetPreviewService.KIND_COMMANDE, analysis.openEngage);
        consumedByKind.put(BudgetPreviewService.KIND_FACTURE, analysis.liquideTotal);
        consumedByKind.put(BudgetPreviewService.KIND_FACTURE_EN_COURS, analysis.factureEnCours);
        Map<String, Double> projectedByKind = new LinkedHashMap<>();
        projectedByKind.put(BudgetPreviewService.KIND_COMMANDE, analysis.projEngTarget);
        projectedByKind.put(BudgetPreviewService.KIND_FACTURE, analysis.projLiqTarget);
        projectedByKind.put(BudgetPreviewService.KIND_FACTURE_EN_COURS, analysis.projFactureEnCoursTarget);
        analysis.remaining = round2(budgetFormulaEvaluator.evalRemaining(cfg, analysis.allocated, consumedByKind, ctx.getSources()));
        analysis.projRemaining = round2(budgetFormulaEvaluator.evalRemaining(cfg, analysis.allocated, projectedByKind, ctx.getSources()));
        analysis.projRemainingEnd = round2(budgetFormulaEvaluator.evalRemaining(cfg, analysis.allocated,
                Map.of(BudgetPreviewService.KIND_COMMANDE, analysis.projEngEnd, BudgetPreviewService.KIND_FACTURE, analysis.projLiqEnd,
                        BudgetPreviewService.KIND_FACTURE_EN_COURS, analysis.projFactureEnCoursEnd), ctx.getSources()));
        double engageExposure = round2(analysis.openEngage + analysis.engageFerme);
        double factureExposure = round2(analysis.liquideTotal + analysis.factureEnCours);
        analysis.disponibleProjete = round2(analysis.allocated - Math.max(engageExposure, factureExposure));
        analysis.projExposureTarget = round2(Math.max(analysis.projEngTarget + analysis.projEngFermeTarget,
                analysis.projLiqTarget + analysis.projFactureEnCoursTarget));
        analysis.projExposureEnd = round2(Math.max(analysis.projEngEnd + analysis.projEngFermeEnd,
                analysis.projLiqEnd + analysis.projFactureEnCoursEnd));
        analysis.projDisponibleTarget = round2(analysis.allocated - analysis.projExposureTarget);
        analysis.projDisponibleEnd = round2(analysis.allocated - analysis.projExposureEnd);
        analysis.resteALiquider = round2(Math.max(0d, analysis.engageFerme - analysis.liquideTotal));
        analysis.rate = consumptionRate(analysis.allocated, analysis.liquideTotal);
    }

    private double consumptionRate(double allocated, double liquideTotal) {
        if (allocated > 0) return liquideTotal / allocated;
        return liquideTotal > 0 ? 1d : 0d;
    }

    private void setStatuses(KeyAnalysis analysis, BudgetPreviewContext ctx, int yellow, LocalDate today) {
        analysis.depassementReel = analysis.remaining < 0;
        analysis.depassementEngagement = analysis.disponibleProjete < 0;
        analysis.depassementProjete = analysis.allocated > 0 && analysis.projExposureTarget > analysis.allocated;
        analysis.depassementProjeteFinExercice = analysis.allocated > 0 && analysis.projExposureEnd > analysis.allocated;
        analysis.currentStatus = keyCurrentStatus(analysis, yellow);
        analysis.forecastStatus = keyForecastStatus(analysis, yellow);
        analysis.reach = budgetForecaster.estimateReachDate(reachDateRequest(analysis, ctx, today));
        analysis.riskStatus = keyRiskStatus(analysis, yellow);
        analysis.riskMessage = riskMessage(analysis.depassementReel, analysis.depassementEngagement,
                analysis.reach, analysis.remaining, analysis.disponibleProjete);
    }

    private String keyCurrentStatus(KeyAnalysis analysis, int yellow) {
        if (analysis.depassementReel || analysis.depassementEngagement) return K_EXCEEDED;
        if (analysis.rate * 100 >= yellow) return K_WARNING;
        return "ok";
    }

    private String keyForecastStatus(KeyAnalysis analysis, int yellow) {
        if (analysis.depassementProjete) return K_EXCEEDED;
        if (analysis.allocated > 0 && analysis.projExposureTarget / analysis.allocated * 100 >= yellow) return K_WARNING;
        return "ok";
    }

    private String keyRiskStatus(KeyAnalysis analysis, int yellow) {
        if (analysis.depassementReel || analysis.depassementEngagement
                || analysis.depassementProjete || analysis.depassementProjeteFinExercice) return K_EXCEEDED;
        if (analysis.allocated > 0 && analysis.projExposureEnd / analysis.allocated * 100 >= yellow) return K_WARNING;
        return "ok";
    }

    private BudgetForecaster.ReachDateRequest reachDateRequest(KeyAnalysis analysis, BudgetPreviewContext ctx, LocalDate today) {
        return new BudgetForecaster.ReachDateRequest()
                .allocated(analysis.allocated)
                .sources(ctx.getSources())
                .consumption(ctx.getConsumption())
                .key(analysis.key)
                .periodStart(ctx.getPeriodStart())
                .today(today)
                .periodEnd(ctx.getPeriodEnd());
    }

    private PointerRowInput pointerRowInput(BudgetPreviewContext ctx, KeyAnalysis analysis) {
        PointerRowInput input = new PointerRowInput();
        input.ctx = ctx;
        input.key = analysis.key;
        input.budget = analysis.budget;
        input.allocated = analysis.allocated;
        input.engage = analysis.engage;
        input.liquide = analysis.liquide;
        input.factureEnCoursAnalysis = analysis.factureEnCoursAnalysis;
        input.engageFermeAnalysis = analysis.engageFermeAnalysis;
        input.synthese = synthese(syntheseInput(analysis));
        input.forecast = forecast(forecastInput(analysis));
        return input;
    }

    private SyntheseInput syntheseInput(KeyAnalysis analysis) {
        SyntheseInput input = new SyntheseInput();
        input.allocated = analysis.allocated;
        input.openEngage = analysis.openEngage;
        input.engageFerme = analysis.engageFerme;
        input.resteALiquider = analysis.resteALiquider;
        input.liquideTotal = analysis.liquideTotal;
        input.factureEnCours = analysis.factureEnCours;
        input.remaining = analysis.remaining;
        input.disponibleProjete = analysis.disponibleProjete;
        input.rate = analysis.rate;
        input.currentStatus = analysis.currentStatus;
        input.forecastStatus = analysis.forecastStatus;
        input.depassementReel = analysis.depassementReel;
        input.depassementEngagement = analysis.depassementEngagement;
        input.depassementProjete = analysis.depassementProjete;
        return input;
    }

    private ForecastInput forecastInput(KeyAnalysis analysis) {
        ForecastInput input = new ForecastInput();
        input.projEngTarget = analysis.projEngTarget;
        input.projLiqTarget = analysis.projLiqTarget;
        input.projFactureEnCoursTarget = analysis.projFactureEnCoursTarget;
        input.projEngEnd = analysis.projEngEnd;
        input.projLiqEnd = analysis.projLiqEnd;
        input.projFactureEnCoursEnd = analysis.projFactureEnCoursEnd;
        input.projRemaining = analysis.projRemaining;
        input.projDisponibleTarget = analysis.projDisponibleTarget;
        input.projRemainingEnd = analysis.projRemainingEnd;
        input.projDisponibleEnd = analysis.projDisponibleEnd;
        input.projectedTotal = analysis.projExposureTarget;
        input.projectedTotalEnd = analysis.projExposureEnd;
        input.depassementProjete = analysis.depassementProjete;
        input.depassementProjeteFinExercice = analysis.depassementProjeteFinExercice;
        input.reach = analysis.reach;
        input.riskStatus = analysis.riskStatus;
        input.riskMessage = analysis.riskMessage;
        return input;
    }

    private String riskMessage(boolean depassementReel, boolean depassementEngagement, String reach,
                               double remaining, double disponibleProjete) {
        if (depassementReel) return "Budget déjà dépassé de " + budgetFormat.frAmount(-remaining) + " (consommé > alloué).";
        if (depassementEngagement) return "Dépassement d'engagement : engagé + facture en cours excèdent le restant de "
                + budgetFormat.frAmount(-disponibleProjete) + ".";
        if (reach != null) return "Dépassement prévu le " + budgetFormat.frDate(LocalDate.parse(reach)) + " (avant la fin d'exercice).";
        return "Aucun dépassement prévu sur l'exercice.";
    }

    private Map<String, Object> synthese(SyntheseInput input) {
        Map<String, Object> synthese = new LinkedHashMap<>();
        synthese.put("openEngage", round2(input.openEngage));
        synthese.put(K_ENGAGE_FERME, round2(input.engageFerme));
        synthese.put("engageLivre", round2(input.engageFerme));
        synthese.put("engageTotal", round2(input.openEngage + input.engageFerme));
        synthese.put("resteALiquider", input.resteALiquider);
        synthese.put(K_LIQUIDE, round2(input.liquideTotal));
        synthese.put(K_FACTURE_EN_COURS, round2(input.factureEnCours));
        synthese.put("remaining", input.remaining);
        synthese.put("disponibleReel", round2(input.allocated - input.liquideTotal));
        synthese.put("disponibleProjete", input.disponibleProjete);
        synthese.put("consumptionRate", round2(input.rate * 100));
        synthese.put("currentStatus", input.currentStatus);
        synthese.put("forecastStatus", input.forecastStatus);
        synthese.put(K_STATUS, input.currentStatus);
        synthese.put("depassementReel", input.depassementReel);
        synthese.put("depassementEngagement", input.depassementEngagement);
        synthese.put("depassementProjete", input.depassementProjete);
        return synthese;
    }

    private Map<String, Object> forecast(ForecastInput input) {
        Map<String, Object> forecast = new LinkedHashMap<>();
        forecast.put("projectedEngageAtTarget", round2(input.projEngTarget));
        forecast.put("projectedLiquideAtTarget", round2(input.projLiqTarget));
        forecast.put("projectedFactureEnCoursAtTarget", round2(input.projFactureEnCoursTarget));
        forecast.put("projectedEngageAtFiscalEnd", round2(input.projEngEnd));
        forecast.put("projectedLiquideAtFiscalEnd", round2(input.projLiqEnd));
        forecast.put("projectedFactureEnCoursAtFiscalEnd", round2(input.projFactureEnCoursEnd));
        forecast.put("projectedRemainingAtTarget", input.projRemaining);
        forecast.put("projectedDisponibleAtTarget", input.projDisponibleTarget);
        forecast.put("projectedRemainingAtFiscalEnd", input.projRemainingEnd);
        forecast.put("projectedDisponibleAtFiscalEnd", input.projDisponibleEnd);
        forecast.put("projectedExposureAtTarget", input.projectedTotal);
        forecast.put("projectedExposureAtFiscalEnd", input.projectedTotalEnd);
        forecast.put("depassementProjete", input.depassementProjete);
        forecast.put("depassementProjeteFinExercice", input.depassementProjeteFinExercice);
        forecast.put("estimatedThresholdReachDate", input.reach);
        forecast.put("riskStatus", input.riskStatus);
        forecast.put("riskMessage", input.riskMessage);
        return forecast;
    }

    private Map<String, Object> pointerRow(PointerRowInput input) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("axisKey", budgetFormat.displayKey(input.key));
        Map<String, String> axisValues = new LinkedHashMap<>();
        if (!input.ctx.getAxes().isEmpty()) {
            List<String> parts = BudgetKeys.values(input.key);
            for (int i = 0; i < input.ctx.getAxes().size() && i < parts.size(); i++) axisValues.put(input.ctx.getAxes().get(i).getKey(), parts.get(i));
        }
        row.put("axes", axisValues);
        if (input.budget != null && input.budget.get(K_LABEL) != null) row.put(K_LABEL, input.budget.get(K_LABEL));
        if (input.budget != null && input.budget.get(K_CURRENCY) != null) row.put(K_CURRENCY, input.budget.get(K_CURRENCY));
        row.put(K_ALLOCATED, round2(input.allocated));
        row.put("engage", input.engage);
        row.put(K_ENGAGE_FERME, input.engageFermeAnalysis);
        row.put(K_LIQUIDE, input.liquide);
        row.put(K_FACTURE_EN_COURS, input.factureEnCoursAnalysis);
        row.put("synthese", input.synthese);
        row.put("forecast", input.forecast);
        row.put("topGroups", groupBreakdownService.topGroupsFor(input.key, input.ctx.getConsumption()));
        return row;
    }

    private Map<String, Object> totals(TotalsInput input) {
        Map<String, Object> totals = equation(input.equation);
        totals.put("projectedEngage", round2(input.totProjEngage));
        totals.put("projectedLiquide", round2(input.totProjLiquide));
        totals.put("projectedFactureEnCours", round2(input.totProjFactureEnCours));
        totals.put("projectedRemaining", round2(input.totProjRemaining));
        totals.put("projectedDisponible", round2(input.totProjDisponible));
        totals.put("projectedExposure", round2(input.totProjected));
        totals.put("consumptionRate", input.equation.totAlloc > 0 ? round2(input.equation.totLiquide / input.equation.totAlloc * 100) : 0);
        totals.put("currentStatus", input.totCurrentStatus);
        totals.put("forecastStatus", input.totForecastStatus);
        totals.put(K_STATUS, input.totCurrentStatus);
        return totals;
    }

    private Map<String, Object> equation(EquationInput input) {
        Map<String, Object> equation = new LinkedHashMap<>();
        equation.put(K_ALLOCATED, round2(input.totAlloc));
        equation.put("openEngage", round2(input.totEngage));
        equation.put(K_ENGAGE_FERME, round2(input.totEngageFerme));
        equation.put("engageLivre", round2(input.totEngageFerme));
        equation.put("engageTotal", round2(input.totEngage + input.totEngageFerme));
        equation.put("resteALiquider", round2(input.totResteALiquider));
        equation.put(K_LIQUIDE, round2(input.totLiquide));
        equation.put(K_FACTURE_EN_COURS, round2(input.totFactureEnCours));
        equation.put("remaining", round2(input.totRemaining));
        equation.put("disponibleReel", round2(input.totAlloc - input.totLiquide));
        equation.put("disponibleProjete", input.totDisponible);
        return equation;
    }

    private static final class SyntheseInput {
        private double allocated;
        private double openEngage;
        private double engageFerme;
        private double resteALiquider;
        private double liquideTotal;
        private double factureEnCours;
        private double remaining;
        private double disponibleProjete;
        private double rate;
        private String currentStatus;
        private String forecastStatus;
        private boolean depassementReel;
        private boolean depassementEngagement;
        private boolean depassementProjete;
    }

    private static final class ForecastInput {
        private double projEngTarget;
        private double projLiqTarget;
        private double projFactureEnCoursTarget;
        private double projEngEnd;
        private double projLiqEnd;
        private double projFactureEnCoursEnd;
        private double projRemaining;
        private double projDisponibleTarget;
        private double projRemainingEnd;
        private double projDisponibleEnd;
        private double projectedTotal;
        private double projectedTotalEnd;
        private boolean depassementProjete;
        private boolean depassementProjeteFinExercice;
        private String reach;
        private String riskStatus;
        private String riskMessage;
    }

    private static final class PointerRowInput {
        private BudgetPreviewContext ctx;
        private String key;
        private Map<String, Object> budget;
        private double allocated;
        private Map<String, Object> engage;
        private Map<String, Object> liquide;
        private Map<String, Object> factureEnCoursAnalysis;
        private Map<String, Object> engageFermeAnalysis;
        private Map<String, Object> synthese;
        private Map<String, Object> forecast;
    }

    private static final class EquationInput {
        private double totAlloc;
        private double totEngage;
        private double totEngageFerme;
        private double totResteALiquider;
        private double totLiquide;
        private double totFactureEnCours;
        private double totRemaining;
        private double totDisponible;
    }

    private static final class TotalsInput {
        private EquationInput equation;
        private double totProjEngage;
        private double totProjLiquide;
        private double totProjFactureEnCours;
        private double totProjRemaining;
        private double totProjDisponible;
        private double totProjected;
        private String totCurrentStatus;
        private String totForecastStatus;
    }
}
