package com.anomaly.detection.budget.service.tenant;

import com.anomaly.detection.budget.dto.BudgetTemplateDTO;
import com.anomaly.detection.budget.service.preview.BudgetPreviewService;
import com.anomaly.detection.connector.entity.ErpConnector;
import com.anomaly.detection.connector.repository.ErpConnectorRepository;
import com.anomaly.detection.tenant.entity.TenantErpConnection;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.anomaly.detection.common.util.NumberUtil.round2;

@Service
public class TenantBudgetConsolidationService {

    private static final String KEY_ALLOCATED = "allocated";
    private static final String KEY_CONSUMED_UNTIL = "consumedUntil";
    private static final String KEY_FACTURE_EN_COURS = "factureEnCours";
    private static final String KEY_LIQUIDE = "liquide";
    private static final String KEY_MESSAGE = "message";
    private static final String KEY_OPEN_ENGAGE = "openEngage";
    private static final String KEY_PERIOD_END = "periodEnd";
    private static final String KEY_PERIOD_START = "periodStart";
    private static final String KEY_REMAINING = "remaining";
    private static final String KEY_STATUS = "status";
    private static final String KEY_TARGET_DATE = "targetDate";
    private static final String KEY_WARNINGS = "warnings";

    private final ErpConnectorRepository repository;
    private final BudgetPreviewService budgetPreviewService;
    private final TenantBudgetScopeService scopeService;

    private record ScopeSelection(List<TenantErpConnection> scope, Map<String, Object> response) {}

    private static final class ConsolidationAccumulator {
        private final List<Map<String, Object>> connectors = new ArrayList<>();
        private final List<Map<String, Object>> pointers = new ArrayList<>();
        private final List<String> warnings = new ArrayList<>();
        private double alloc;
        private double openEngage;
        private double liquide;
        private double factureEnCours;
        private double remaining;
        private double projEngage;
        private double projLiquide;
        private double projFactureEnCours;
        private double projRemaining;
        private String globalReach;
        private String firstPeriodStart;
        private String firstPeriodEnd;
        private String firstTargetDate;
        private String firstConsumedUntil;
        private Map<String, Object>[] forecastBuckets;
        private final double[] sumActualEngage = new double[12];
        private final double[] sumActualLiquide = new double[12];
        private final double[] sumActualFactureEnCours = new double[12];
        private final double[] sumForecastEngage = new double[12];
        private final double[] sumForecastLiquide = new double[12];
        private final double[] sumExpectedEngage = new double[12];
        private final double[] sumExpectedLiquide = new double[12];
        private final boolean[] hasForecastE = new boolean[12];
        private final boolean[] hasForecastL = new boolean[12];
        private final boolean[] hasExpectedE = new boolean[12];
        private final boolean[] hasExpectedL = new boolean[12];
    }

    public TenantBudgetConsolidationService(ErpConnectorRepository repository,
                                            BudgetPreviewService budgetPreviewService,
                                            TenantBudgetScopeService scopeService) {
        this.repository = repository;
        this.budgetPreviewService = budgetPreviewService;
        this.scopeService = scopeService;
    }

    // Each budget connector is analysed on its own — no cross-connector consolidation. When a
    // tenant has several budget connectors the caller must pick one (needs_selection otherwise).
    Map<String, Object> budgetAnalysisForTenant(UUID tenantId, LocalDate targetDate, UUID connectorId) {
        List<TenantErpConnection> enabled = scopeService.budgetEnabledConnections(tenantId);
        List<Map<String, Object>> budgetConnectors = scopeService.budgetConnectorsList(enabled);
        ScopeSelection selection = selectScope(enabled, budgetConnectors, connectorId);
        if (selection.response() != null) return selection.response();

        ConsolidationAccumulator acc = consolidate(selection.scope(), targetDate);
        return consolidatedOutput(selection.scope(), budgetConnectors, connectorId, acc);
    }

    private ScopeSelection selectScope(List<TenantErpConnection> enabled, List<Map<String, Object>> budgetConnectors,
            UUID connectorId) {
        if (connectorId != null) {
            return new ScopeSelection(enabled.stream().filter(l -> connectorId.equals(l.getConnectorId())).toList(), null);
        }
        if (enabled.size() <= 1) {
            return new ScopeSelection(enabled, null);
        }
        Map<String, Object> response = new LinkedHashMap<>();
        response.put(KEY_STATUS, "needs_selection");
        response.put("configured", true);
        response.put("budgetConnectors", budgetConnectors);
        response.put(KEY_MESSAGE, "Plusieurs connecteurs budget — choisissez un connecteur.");
        return new ScopeSelection(List.of(), response);
    }

    private ConsolidationAccumulator consolidate(List<TenantErpConnection> scope, LocalDate targetDate) {
        ConsolidationAccumulator acc = new ConsolidationAccumulator();
        for (TenantErpConnection link : scope) {
            accumulateConnector(acc, link, targetDate);
        }
        return acc;
    }

    private void accumulateConnector(ConsolidationAccumulator acc, TenantErpConnection link, LocalDate targetDate) {
        ErpConnector erp = repository.findById(link.getConnectorId()).orElse(null);
        BudgetTemplateDTO cfg = erp == null ? null : scopeService.effectiveBudgetTemplate(link, erp);
        if (erp == null || cfg == null) return;
        Map<String, Object> result = budgetPreviewService.analysis(erp, cfg, targetDate, link.getExternalId());
        Map<String, Object> entry = connectorEntry(erp, link, result);
        acc.connectors.add(entry);
        if ("ok".equals(result.get(KEY_STATUS))) {
            accumulateOkResult(acc, erp, entry, result);
        }
    }

    private Map<String, Object> connectorEntry(ErpConnector erp, TenantErpConnection link, Map<String, Object> result) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("connectorId", erp.getId());
        entry.put("connectorName", erp.getName());
        entry.put("connectorColor", erp.getColor());
        entry.put("externalId", link.getExternalId());
        entry.put(KEY_STATUS, result.get(KEY_STATUS));
        if (result.get(KEY_MESSAGE) != null) entry.put(KEY_MESSAGE, result.get(KEY_MESSAGE));
        return entry;
    }

    private void accumulateOkResult(ConsolidationAccumulator acc, ErpConnector erp,
            Map<String, Object> entry, Map<String, Object> result) {
        copyOkMetadata(entry, result);
        capturePeriodMarkers(acc, result);
        appendPointers(acc, erp, result.get("pointers"));
        addTotals(acc, result.get("totals"));
        updateGlobalReach(acc, result.get("estimatedGlobalThresholdReachDate"));
        addMonthlyForecast(acc, result.get("monthlyForecast"));
    }

    private void copyOkMetadata(Map<String, Object> entry, Map<String, Object> result) {
        entry.put("fiscalYear", result.get("fiscalYear"));
        entry.put(KEY_PERIOD_START, result.get(KEY_PERIOD_START));
        entry.put(KEY_PERIOD_END, result.get(KEY_PERIOD_END));
        entry.put(KEY_TARGET_DATE, result.get(KEY_TARGET_DATE));
        entry.put(KEY_CONSUMED_UNTIL, result.get(KEY_CONSUMED_UNTIL));
        entry.put(KEY_WARNINGS, result.get(KEY_WARNINGS));
    }

    private void capturePeriodMarkers(ConsolidationAccumulator acc, Map<String, Object> result) {
        String periodStart = String.valueOf(result.get(KEY_PERIOD_START));
        if (acc.firstPeriodStart == null) acc.firstPeriodStart = periodStart;
        else if (!acc.firstPeriodStart.equals(periodStart)) {
            acc.warnings.add("Les connecteurs n'ont pas le même début d'exercice (" + acc.firstPeriodStart + " vs " + periodStart
                    + ") — les mois de la prévision globale sont agrégés par position dans l'exercice.");
        }
        if (acc.firstPeriodEnd == null && result.get(KEY_PERIOD_END) != null) acc.firstPeriodEnd = String.valueOf(result.get(KEY_PERIOD_END));
        if (acc.firstTargetDate == null && result.get(KEY_TARGET_DATE) != null) acc.firstTargetDate = String.valueOf(result.get(KEY_TARGET_DATE));
        if (acc.firstConsumedUntil == null && result.get(KEY_CONSUMED_UNTIL) != null) acc.firstConsumedUntil = String.valueOf(result.get(KEY_CONSUMED_UNTIL));
    }

    private void appendPointers(ConsolidationAccumulator acc, ErpConnector erp, Object pointersValue) {
        if (!(pointersValue instanceof List<?> list)) return;
        for (Object o : list) {
            if (o instanceof Map<?, ?> r) {
                Map<String, Object> row = new LinkedHashMap<>();
                for (Map.Entry<?, ?> e : r.entrySet()) row.put(String.valueOf(e.getKey()), e.getValue());
                row.put("connectorName", erp.getName());
                acc.pointers.add(row);
            }
        }
    }

    private void addTotals(ConsolidationAccumulator acc, Object totalsValue) {
        if (!(totalsValue instanceof Map<?, ?> t)) return;
        acc.alloc += num(t.get(KEY_ALLOCATED));
        acc.openEngage += num(t.get(KEY_OPEN_ENGAGE));
        acc.liquide += num(t.get(KEY_LIQUIDE));
        acc.factureEnCours += num(t.get(KEY_FACTURE_EN_COURS));
        acc.remaining += num(t.get(KEY_REMAINING));
        acc.projEngage += num(t.get("projectedEngage"));
        acc.projLiquide += num(t.get("projectedLiquide"));
        acc.projFactureEnCours += num(t.get("projectedFactureEnCours"));
        acc.projRemaining += num(t.get("projectedRemaining"));
    }

    private void updateGlobalReach(ConsolidationAccumulator acc, Object reach) {
        if (reach instanceof String rs && (acc.globalReach == null || rs.compareTo(acc.globalReach) < 0)) acc.globalReach = rs;
    }

    private void addMonthlyForecast(ConsolidationAccumulator acc, Object monthlyForecastValue) {
        if (!(monthlyForecastValue instanceof List<?> monthlyForecast)) return;
        ensureForecastBuckets(acc);
        for (int i = 0; i < Math.min(12, monthlyForecast.size()); i++) {
            if (monthlyForecast.get(i) instanceof Map<?, ?> bucket) {
                addMonthlyBucket(acc, bucket, i);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void ensureForecastBuckets(ConsolidationAccumulator acc) {
        if (acc.forecastBuckets == null) acc.forecastBuckets = new Map[12];
    }

    private void addMonthlyBucket(ConsolidationAccumulator acc, Map<?, ?> bucket, int index) {
        if (acc.forecastBuckets[index] == null) {
            Map<String, Object> base = new LinkedHashMap<>();
            base.put("month", bucket.get("month"));
            base.put("year", bucket.get("year"));
            acc.forecastBuckets[index] = base;
        }
        acc.sumActualEngage[index] += num(bucket.get("actualEngage"));
        acc.sumActualLiquide[index] += num(bucket.get("actualLiquide"));
        acc.sumActualFactureEnCours[index] += num(bucket.get("actualFactureEnCours"));
        addOptionalNumber(bucket.get("forecastEngage"), acc.sumForecastEngage, acc.hasForecastE, index);
        addOptionalNumber(bucket.get("forecastLiquide"), acc.sumForecastLiquide, acc.hasForecastL, index);
        addOptionalNumber(bucket.get("expectedEngage"), acc.sumExpectedEngage, acc.hasExpectedE, index);
        addOptionalNumber(bucket.get("expectedLiquide"), acc.sumExpectedLiquide, acc.hasExpectedL, index);
    }

    private void addOptionalNumber(Object value, double[] sums, boolean[] present, int index) {
        if (value instanceof Number n) {
            sums[index] += n.doubleValue();
            present[index] = true;
        }
    }

    private Map<String, Object> consolidatedOutput(List<TenantErpConnection> scope, List<Map<String, Object>> budgetConnectors,
            UUID connectorId, ConsolidationAccumulator acc) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(KEY_STATUS, "ok");
        out.put("configured", !budgetConnectors.isEmpty());
        out.put("budgetConnectors", budgetConnectors);
        UUID selectedConnectorId = connectorId;
        if (selectedConnectorId == null && scope.size() == 1) selectedConnectorId = scope.get(0).getConnectorId();
        out.put("selectedConnectorId", selectedConnectorId);
        out.put("connectors", acc.connectors);
        if (acc.firstPeriodStart != null) out.put(KEY_PERIOD_START, acc.firstPeriodStart);
        if (acc.firstPeriodEnd != null) out.put(KEY_PERIOD_END, acc.firstPeriodEnd);
        if (acc.firstTargetDate != null) out.put(KEY_TARGET_DATE, acc.firstTargetDate);
        if (acc.firstConsumedUntil != null) out.put(KEY_CONSUMED_UNTIL, acc.firstConsumedUntil);
        out.put("pointers", acc.pointers);
        out.put("monthlyForecast", monthlyForecast(monthlyForecastInput(acc)));
        double projected = acc.projLiquide + acc.openEngage + acc.factureEnCours;
        double disponibleProjete = round2(acc.remaining - acc.openEngage - acc.factureEnCours);
        out.put("totals", totals(totalsInput(acc, projected, disponibleProjete)));
        out.put("equation", equation(acc.alloc, acc.openEngage, acc.liquide, acc.factureEnCours, acc.remaining, disponibleProjete));
        out.put("estimatedGlobalThresholdReachDate", acc.globalReach);
        out.put(KEY_WARNINGS, acc.warnings);
        return out;
    }

    private MonthlyForecastInput monthlyForecastInput(ConsolidationAccumulator acc) {
        MonthlyForecastInput monthlyForecastInput = new MonthlyForecastInput();
        monthlyForecastInput.forecastBuckets = acc.forecastBuckets;
        monthlyForecastInput.sumActualEngage = acc.sumActualEngage;
        monthlyForecastInput.sumActualLiquide = acc.sumActualLiquide;
        monthlyForecastInput.sumActualFactureEnCours = acc.sumActualFactureEnCours;
        monthlyForecastInput.sumForecastEngage = acc.sumForecastEngage;
        monthlyForecastInput.sumForecastLiquide = acc.sumForecastLiquide;
        monthlyForecastInput.sumExpectedEngage = acc.sumExpectedEngage;
        monthlyForecastInput.sumExpectedLiquide = acc.sumExpectedLiquide;
        monthlyForecastInput.hasForecastE = acc.hasForecastE;
        monthlyForecastInput.hasForecastL = acc.hasForecastL;
        monthlyForecastInput.hasExpectedE = acc.hasExpectedE;
        monthlyForecastInput.hasExpectedL = acc.hasExpectedL;
        monthlyForecastInput.alloc = acc.alloc;
        return monthlyForecastInput;
    }

    private TenantTotalsInput totalsInput(ConsolidationAccumulator acc, double projected, double disponibleProjete) {
        TenantTotalsInput totalsInput = new TenantTotalsInput();
        totalsInput.alloc = acc.alloc;
        totalsInput.openEngage = acc.openEngage;
        totalsInput.liquide = acc.liquide;
        totalsInput.factureEnCours = acc.factureEnCours;
        totalsInput.remaining = acc.remaining;
        totalsInput.disponibleProjete = disponibleProjete;
        totalsInput.projEngage = acc.projEngage;
        totalsInput.projLiquide = acc.projLiquide;
        totalsInput.projFactureEnCours = acc.projFactureEnCours;
        totalsInput.projRemaining = acc.projRemaining;
        totalsInput.projected = projected;
        totalsInput.currentStatus = currentStatus(acc, disponibleProjete);
        totalsInput.forecastStatus = forecastStatus(acc.alloc, projected);
        return totalsInput;
    }

    private String currentStatus(ConsolidationAccumulator acc, double disponibleProjete) {
        if (acc.remaining < 0 || disponibleProjete < 0) return "exceeded";
        if (acc.alloc > 0 && acc.liquide / acc.alloc * 100 >= 75) return "warning";
        return "ok";
    }

    private String forecastStatus(double alloc, double projected) {
        if (alloc > 0 && projected > alloc) return "exceeded";
        if (alloc > 0 && projected / alloc * 100 >= 75) return "warning";
        return "ok";
    }

    private List<Map<String, Object>> monthlyForecast(MonthlyForecastInput input) {
        List<Map<String, Object>> monthlyForecast = new ArrayList<>();
        if (input.forecastBuckets == null) return monthlyForecast;
        double cum = 0;
        for (int i = 0; i < 12; i++) {
            if (input.forecastBuckets[i] == null) continue;
            cum += cumulativeSpend(input, i);
            monthlyForecast.add(monthlyForecastRow(input, i, cum));
        }
        return monthlyForecast;
    }

    private double cumulativeSpend(MonthlyForecastInput input, int index) {
        return input.sumActualEngage[index] + input.sumActualLiquide[index] + input.sumActualFactureEnCours[index]
                + (input.hasForecastE[index] ? input.sumForecastEngage[index] : 0)
                + (input.hasForecastL[index] ? input.sumForecastLiquide[index] : 0);
    }

    private Map<String, Object> monthlyForecastRow(MonthlyForecastInput input, int index, double cumulativeSpend) {
        Map<String, Object> row = input.forecastBuckets[index];
        row.put("actualEngage", round2(input.sumActualEngage[index]));
        row.put("actualLiquide", round2(input.sumActualLiquide[index]));
        row.put("actualFactureEnCours", round2(input.sumActualFactureEnCours[index]));
        row.put("expectedEngage", input.hasExpectedE[index] ? round2(input.sumExpectedEngage[index]) : null);
        row.put("expectedLiquide", input.hasExpectedL[index] ? round2(input.sumExpectedLiquide[index]) : null);
        row.put("forecastEngage", input.hasForecastE[index] ? round2(input.sumForecastEngage[index]) : null);
        row.put("forecastLiquide", input.hasForecastL[index] ? round2(input.sumForecastLiquide[index]) : null);
        row.put("cumulativeRemaining", round2(input.alloc - cumulativeSpend));
        return row;
    }

    private Map<String, Object> totals(TenantTotalsInput input) {
        Map<String, Object> totals = new LinkedHashMap<>();
        totals.put(KEY_ALLOCATED, round2(input.alloc));
        totals.put(KEY_OPEN_ENGAGE, round2(input.openEngage));
        totals.put(KEY_LIQUIDE, round2(input.liquide));
        totals.put(KEY_FACTURE_EN_COURS, round2(input.factureEnCours));
        totals.put(KEY_REMAINING, round2(input.remaining));
        totals.put("disponibleProjete", input.disponibleProjete);
        totals.put("projectedEngage", round2(input.projEngage));
        totals.put("projectedLiquide", round2(input.projLiquide));
        totals.put("projectedFactureEnCours", round2(input.projFactureEnCours));
        totals.put("projectedRemaining", round2(input.projRemaining));
        totals.put("projectedExposure", round2(input.projected));
        totals.put("consumptionRate", input.alloc > 0 ? round2(input.liquide / input.alloc * 100) : 0);
        totals.put("currentStatus", input.currentStatus);
        totals.put("forecastStatus", input.forecastStatus);
        totals.put(KEY_STATUS, input.currentStatus);
        return totals;
    }

    private Map<String, Object> equation(double alloc, double openEngage, double liquide,
                                         double factureEnCours, double remaining, double disponibleProjete) {
        Map<String, Object> equation = new LinkedHashMap<>();
        equation.put(KEY_ALLOCATED, round2(alloc));
        equation.put(KEY_OPEN_ENGAGE, round2(openEngage));
        equation.put(KEY_LIQUIDE, round2(liquide));
        equation.put(KEY_FACTURE_EN_COURS, round2(factureEnCours));
        equation.put(KEY_REMAINING, round2(remaining));
        equation.put("disponibleProjete", disponibleProjete);
        return equation;
    }

    private static double num(Object o) {
        return o instanceof Number n ? n.doubleValue() : 0d;
    }

    private static final class MonthlyForecastInput {
        private Map<String, Object>[] forecastBuckets;
        private double[] sumActualEngage;
        private double[] sumActualLiquide;
        private double[] sumActualFactureEnCours;
        private double[] sumForecastEngage;
        private double[] sumForecastLiquide;
        private double[] sumExpectedEngage;
        private double[] sumExpectedLiquide;
        private boolean[] hasForecastE;
        private boolean[] hasForecastL;
        private boolean[] hasExpectedE;
        private boolean[] hasExpectedL;
        private double alloc;
    }

    private static final class TenantTotalsInput {
        private double alloc;
        private double openEngage;
        private double liquide;
        private double factureEnCours;
        private double remaining;
        private double disponibleProjete;
        private double projEngage;
        private double projLiquide;
        private double projFactureEnCours;
        private double projRemaining;
        private double projected;
        private String currentStatus;
        private String forecastStatus;
    }
}
