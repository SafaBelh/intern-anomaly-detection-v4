import { useCallback, useEffect, useMemo, useState } from "react";
import { useSession } from "@/features/auth/model/useSession";
import { selectCommandesForTenant, selectInvoicesForTenant } from "@/features/documents/model/documentSelectors";
import { selectTenants } from "@/features/tenants/model/tenantSelectors";
import { useAppSelector } from "@/store/hooks";
import { loadCommandesForTenant, loadInvoicesForTenant, loadTenants } from "@/shared/model/dataLoaders";
import { getBudgetAnalysis, getBudgetConnectors, getBudgetSeriesAnalysis } from "@/features/budget/api/BudgetApi";
import { logError } from "@/shared/utils/logError";
import {
  bestSeriesDisplayName,
  canonicalBudgetPointerKey,
  cleanDisplayText,
  computeSeasonalRisks,
  CURRENT_EXERCISE_YEAR,
  CURRENT_MONTH_IDX,
  DATA_YEAR,
  displayNameFromDimensions,
  EMPTY_COMMANDES,
  EMPTY_INVOICES,
  seriesNameForInvoice,
  SPEC_INVOICE_BUDGETS,
} from "@/features/budget/utils/budgetHelpers";
import {
  analysisPointerLookupKeys,
  BUDGET_TABS,
  budgetConnectorIdOf,
  buildBudgetRisksFromAnalysis,
  erpTabOrder,
  numberFrom,
  normalizeFactureBudgetSeries,
  rowsFromResponse,
  SERIES_ANALYSIS_TABS,
} from "./BudgetViewModel";

const toCanonicalBudgetPointerKey = (key) => canonicalBudgetPointerKey(key);

const monthIndexOf = (m) => {
  if (typeof m?.month === "number") return m.month - 1;
  const s = String(m?.month ?? "");
  const mm = s.length >= 7 ? Number(s.slice(5, 7)) - 1 : Number(s) - 1;
  return Number.isFinite(mm) ? mm : -1;
};

function findAnalysisPointer(candidates, budgetAnalysisPointerByKey) {
  return candidates
    .map(toCanonicalBudgetPointerKey)
    .map((key) => budgetAnalysisPointerByKey.get(key))
    .find(Boolean);
}

function buildCommandBudgetEntry(s, budgetAnalysisPointerByKey) {
  const actual = Array.from({ length: 12 }, () => 0);
  const hist = Array.from({ length: 12 }, () => 0);
  (s.monthlyBehavior || []).forEach((m) => {
    const i = monthIndexOf(m);
    if (i >= 0 && i < 12) {
      actual[i] = m.currentAmount ?? m.amount ?? 0;
      hist[i] = m.histAmount ?? 0;
    }
  });
  const mf = s.monthlyForecast || {};
  const forecast = Array.from({ length: 12 }, (_, i) => Number(mf[i + 1] ?? mf[String(i + 1)] ?? 0));
  const totalFromSeries = numberFrom(s.total, s.realisedYtd);
  const anomalyMonths = new Set((s.anomalyMonths || []).map((m) => Number(m) - 1));
  const dims = Array.isArray(s.dimensions) ? s.dimensions : [];
  const dimLabel = displayNameFromDimensions(dims);
  const displayLabel = cleanDisplayText(dimLabel || bestSeriesDisplayName(s));
  const analysisPointer = findAnalysisPointer([displayLabel, s.groupKey, s.displayName, s.groupLabel], budgetAnalysisPointerByKey);
  const engageAnalysis = analysisPointer?.engage || {};
  const officialAllocation = analysisPointer ? numberFrom(analysisPointer.allocated) : null;
  const total = numberFrom(engageAnalysis.totalInPeriod, totalFromSeries);
  const cadenceProjection = total + forecast.reduce((sum, value) => sum + numberFrom(value), 0);
  const projection = numberFrom(engageAnalysis.projectedAtFiscalEnd, analysisPointer?.forecast?.projectedEngageAtFiscalEnd, cadenceProjection);
  let budgetAlloue = total;
  if (officialAllocation == null) {
    if (s.budgetAllocated != null) budgetAlloue = Number(s.budgetAllocated);
  } else {
    budgetAlloue = officialAllocation;
  }
  return {
    dimensions: dims,
    budgetCode: displayLabel || cleanDisplayText(s.id),
    label: displayLabel || cleanDisplayText(s.id),
    orderCount: s.count ?? 0,
    totalCommandes: total,
    budgetAlloue,
    projection,
    overrunAmount: Math.max(0, projection - budgetAlloue),
    monthlyProfile: actual,
    monthlyActual: actual,
    monthlyRhythm: hist,
    monthlyForecast: forecast,
    anomalyMonths,
    anomalyCount: s.anomalyCount ?? 0,
  };
}

function buildFactureBudgetEntry(row, budgetAnalysisPointerByKey) {
  const normalized = normalizeFactureBudgetSeries(row);
  const analysisPointer = findAnalysisPointer([normalized.name, row.groupKey, row.displayName, row.groupLabel], budgetAnalysisPointerByKey);
  if (!analysisPointer) return normalized;
  const allocated = numberFrom(analysisPointer.allocated);
  const realised = numberFrom(analysisPointer.synthese?.liquide, analysisPointer.liquide?.totalInPeriod, normalized.currentYearTotal);
  const projected = numberFrom(analysisPointer.liquide?.projectedAtFiscalEnd, analysisPointer.forecast?.projectedLiquideAtFiscalEnd, normalized.projectedYearTotal);
  return {
    ...normalized,
    currentYearTotal: realised,
    annualBudget: allocated,
    autoAnnualBudget: allocated,
    avg: allocated / 12,
    projectedYearTotal: projected,
    exceeded: allocated > 0 && projected > allocated,
  };
}

function buildFactureSeasonalMap(rows) {
  const map = {};
  rows.forEach((s) => {
    const mm = s.monthlyMu || {};
    const mu = Number(s.mu ?? s.average ?? 0);
    const profile = Array.from({ length: 12 }, (_, i) => {
      const v = Number(mm[i + 1] ?? mm[String(i + 1)] ?? 0);
      return v > 0 ? v : mu;
    });
    if (!profile.some((v) => v > 0)) return;
    const key = bestSeriesDisplayName(s);
    const prev = map[key];
    map[key] = prev ? prev.map((v, i) => v + profile[i]) : profile;
  });
  return map;
}

export function useBudgetViewModel() {
  const { tenant, isEngineAdmin } = useSession();
  const [tab, setTab] = useState("suivi");
  const [customBudgets, setCustomBudgets] = useState({});
  const [selectedSeries, setSelectedSeries] = useState(null);
  const [seriesBudgetInput, setSeriesBudgetInput] = useState("");
  const [flaggedSuppliers, setFlaggedSuppliers] = useState(new Set());
  const [adminTenantId, setAdminTenantId] = useState(() => isEngineAdmin ? tenant?.id || "" : "");
  const [budgetConnectors, setBudgetConnectors] = useState([]);
  const [budgetConnectorId, setBudgetConnectorId] = useState(null);
  const [budgetAnalysis, setBudgetAnalysis] = useState(null);
  const [connectorsLoading, setConnectorsLoading] = useState(false);
  const [connectorsTenantId, setConnectorsTenantId] = useState(null);
  const [commandBudgetSeries, setCommandBudgetSeries] = useState([]);
  const [factureSeasonal, setFactureSeasonal] = useState({});
  const [factureBudgetSeries, setFactureBudgetSeries] = useState([]);
  const tenants = useAppSelector(selectTenants);
  const invoicesByTenantId = useAppSelector((state) => state.documents.invoicesByTenantId);
  const adminTenants = useMemo(() => isEngineAdmin ? tenants : [], [isEngineAdmin, tenants]);
  const selectedTenantId = isEngineAdmin ? adminTenantId : tenant?.id;
  const selectedInvoices = useAppSelector((state) => selectInvoicesForTenant(state, selectedTenantId));
  const selectedCommandes = useAppSelector((state) => selectCommandesForTenant(state, selectedTenantId));
  let selectedTenantName;
  if (isEngineAdmin) {
    selectedTenantName = adminTenantId ? adminTenants.find(t => t.id === adminTenantId)?.name : "Tous les tenants";
  } else {
    selectedTenantName = tenant?.name;
  }
  const isErpBudget = budgetConnectors.length > 0;
  const budgetContextReady = !selectedTenantId || connectorsTenantId === selectedTenantId;
  const needsBudgetConnectorSelection = isErpBudget && budgetConnectors.length > 1 && !budgetConnectorId;
  const budgetScopeParams = useMemo(() => ({
    ...(isEngineAdmin && selectedTenantId ? { adminTenantId: selectedTenantId } : {}),
    ...(budgetConnectorId ? { connectorId: budgetConnectorId } : {}),
  }), [isEngineAdmin, selectedTenantId, budgetConnectorId]);

  useEffect(() => {
    if (isEngineAdmin) loadTenants().catch((error) => logError("budget.loadTenants", error));
  }, [isEngineAdmin]);

  useEffect(() => {
    if (!isEngineAdmin) return;
    setAdminTenantId(tenant?.id || "");
  }, [isEngineAdmin, tenant?.id]);

  const handleSelectTenant = useCallback((tenantId) => {
    setAdminTenantId(tenantId);
    setSelectedSeries(null);
    setSeriesBudgetInput("");
    setTab("suivi");
  }, []);

  useEffect(() => {
    if (!selectedTenantId || !isErpBudget || needsBudgetConnectorSelection) { setBudgetAnalysis(null); return; }
    let live = true;
    getBudgetAnalysis(budgetScopeParams)
      .then((res) => { if (live) setBudgetAnalysis(res); })
      .catch((error) => { logError("budget.loadAnalysis", error); if (live) setBudgetAnalysis(null); });
    return () => { live = false; };
  }, [selectedTenantId, isErpBudget, needsBudgetConnectorSelection, budgetScopeParams]);

  const budgetAnalysisPointerByKey = useMemo(() => {
    const map = new Map();
    (budgetAnalysis?.pointers || []).forEach((pointer) => {
      analysisPointerLookupKeys(pointer).forEach((key) => map.set(key, pointer));
    });
    return map;
  }, [budgetAnalysis]);
  const budgetRisks = useMemo(() => buildBudgetRisksFromAnalysis(budgetAnalysis), [budgetAnalysis]);

  useEffect(() => {
    if (!selectedTenantId) { setBudgetConnectors([]); setBudgetConnectorId(null); setConnectorsTenantId(null); setConnectorsLoading(false); return; }
    let live = true;
    setConnectorsLoading(true);
    setConnectorsTenantId(null);
    const params = isEngineAdmin ? { adminTenantId: selectedTenantId } : {};
    getBudgetConnectors(params)
      .then(res => {
        if (!live) return;
        let list;
        if (Array.isArray(res?.budgetConnectors)) list = res.budgetConnectors;
        else if (Array.isArray(res?.connectors)) list = res.connectors;
        else list = rowsFromResponse(res);
        setBudgetConnectors(list);
        setBudgetConnectorId(list.length === 1 ? budgetConnectorIdOf(list[0]) : null);
      })
      .catch((error) => { logError("budget.loadConnectors", error); if (live) { setBudgetConnectors([]); setBudgetConnectorId(null); } })
      .finally(() => { if (live) { setConnectorsTenantId(selectedTenantId); setConnectorsLoading(false); } });
    return () => { live = false; };
  }, [selectedTenantId, isEngineAdmin]);

  const showGlobalDashboard = isEngineAdmin && !adminTenantId;
  const adminTenantsKey = adminTenants.map(t => t.id).join(",");

  useEffect(() => {
    if (!showGlobalDashboard || !adminTenantsKey) return;
    adminTenantsKey.split(",").forEach(id => loadInvoicesForTenant(id).catch((error) => logError("budget.loadAdminTenantInvoices", error)));
  }, [showGlobalDashboard, adminTenantsKey]);

  const allTenantInvoices = useMemo(
    () => adminTenants.flatMap(t => (invoicesByTenantId[t.id] || []).map(i => ({ ...i, tenantId: i.tenantId || t.id }))),
    [adminTenants, invoicesByTenantId],
  );
  const invoices = useMemo(() => selectedTenantId ? selectedInvoices : EMPTY_INVOICES, [selectedTenantId, selectedInvoices]);
  const commandes = useMemo(() => selectedTenantId ? selectedCommandes : EMPTY_COMMANDES, [selectedTenantId, selectedCommandes]);

  useEffect(() => {
    if (!selectedTenantId) return;
    loadInvoicesForTenant(selectedTenantId).catch((error) => logError("budget.loadInvoices", error));
    loadCommandesForTenant(selectedTenantId).catch((error) => logError("budget.loadCommandes", error));
  }, [selectedTenantId]);

  const historicalInvoices = useMemo(() => [], []);

  useEffect(() => {
    if (!selectedTenantId || !isErpBudget || needsBudgetConnectorSelection) { setCommandBudgetSeries([]); return; }
    let live = true;
    const params = { pipelineType: "COMMANDE", ...budgetScopeParams };
    getBudgetSeriesAnalysis(params)
      .then(response => {
        if (!live) return;
        setCommandBudgetSeries(rowsFromResponse(response).map((s) => buildCommandBudgetEntry(s, budgetAnalysisPointerByKey)));
      })
      .catch((error) => { logError("budget.loadCommandSeries", error); if (live) setCommandBudgetSeries([]); });
    return () => { live = false; };
  }, [selectedTenantId, isErpBudget, needsBudgetConnectorSelection, budgetScopeParams, budgetAnalysisPointerByKey]);

  useEffect(() => {
    if (!selectedTenantId || !isErpBudget || needsBudgetConnectorSelection) { setFactureSeasonal({}); setFactureBudgetSeries([]); return; }
    let live = true;
    const params = { pipelineType: "FACTURE", ...budgetScopeParams };
    getBudgetSeriesAnalysis(params)
      .then(response => {
        if (!live) return;
        const rows = rowsFromResponse(response);
        setFactureBudgetSeries(rows.map((row) => buildFactureBudgetEntry(row, budgetAnalysisPointerByKey)));
        setFactureSeasonal(buildFactureSeasonalMap(rows));
      })
      .catch((error) => { logError("budget.loadFactureSeasonal", error); if (live) { setFactureSeasonal({}); setFactureBudgetSeries([]); } });
    return () => { live = false; };
  }, [selectedTenantId, isErpBudget, needsBudgetConnectorSelection, budgetScopeParams, budgetAnalysisPointerByKey]);

  const nowYear = CURRENT_EXERCISE_YEAR;
  const dataYear = DATA_YEAR;
  const nowMonth = CURRENT_MONTH_IDX;
  const { seriesStats, allMonths, totalRealized, totalBudget } = useMemo(() => {
    if (isErpBudget && factureBudgetSeries.length > 0) {
      const months = Array.from({ length: 12 }, (_, index) => `${nowYear}-${String(index + 1).padStart(2, "0")}`);
      return {
        seriesStats: factureBudgetSeries,
        allMonths: months,
        totalRealized: factureBudgetSeries.reduce((sum, series) => sum + Number(series.currentYearTotal || 0), 0),
        totalBudget: factureBudgetSeries.reduce((sum, series) => sum + Number(series.annualBudget || series.autoAnnualBudget || 0), 0),
      };
    }
    const sMap = {};
    const mSet = new Set();
    invoices.forEach(inv => {
      const m = inv.date?.slice(0, 7);
      if (m && Number(m.slice(0, 4)) === dataYear && Number(m.slice(5, 7)) <= nowMonth + 1) mSet.add(`${nowYear}-${m.slice(5, 7)}`);
      const s = seriesNameForInvoice(inv);
      if (!sMap[s]) sMap[s] = { name: s, supplier: inv.supplier || inv.supplierName, label: inv.label, monthly: {} };
      if (m) sMap[s].monthly[m] = (sMap[s].monthly[m] || 0) + inv.amount;
    });
    historicalInvoices.forEach(inv => {
      const s = seriesNameForInvoice(inv);
      if (!sMap[s]) sMap[s] = { name: s, supplier: inv.supplier || inv.supplierName, label: inv.label, monthly: {} };
    });
    const sortedMonths = Array.from(mSet).sort((a, b) => a.localeCompare(b));
    let tReal = 0, tBudg = 0;
    const stats = Object.values(sMap).map((s) => {
      const currentYearTotal = Object.entries(s.monthly)
        .filter(([k]) => k.startsWith(String(dataYear)) && Number(k.slice(5, 7)) <= nowMonth + 1)
        .reduce((a, [, v]) => a + v, 0);
      const historicalByMonth = Array.from({ length: 12 }, () => ({ sum: 0, count: 0 }));
      historicalInvoices.forEach(inv => {
        if (seriesNameForInvoice(inv) !== s.name || !inv.date) return;
        const idx = Number(inv.date.slice(5, 7)) - 1;
        historicalByMonth[idx].sum += inv.amount;
        historicalByMonth[idx].count += 1;
      });
      const historicalPattern = historicalByMonth.map(({ sum, count }) => count ? sum / count : 0);
      const projectedYearTotal = currentYearTotal + historicalPattern.slice(nowMonth + 1).reduce((a, v) => a + v, 0);
      const autoAnnualBudget = SPEC_INVOICE_BUDGETS[s.name] ?? currentYearTotal;
      const annualBudget = customBudgets[s.name] == null ? autoAnnualBudget : customBudgets[s.name];
      const avg = annualBudget / 12;
      tReal += currentYearTotal;
      tBudg += annualBudget;
      return {
        ...s, avg, annualBudget, autoAnnualBudget, projectedYearTotal, historicalPattern,
        currentYearTotal, pct: annualBudget > 0 ? currentYearTotal / annualBudget : 0,
        exceeded: projectedYearTotal > annualBudget,
        seasonalProfile: factureSeasonal[s.name] || null,
      };
    }).sort((a, b) => b.currentYearTotal - a.currentYearTotal);
    return { seriesStats: stats, allMonths: sortedMonths, totalRealized: tReal, totalBudget: tBudg };
  }, [isErpBudget, factureBudgetSeries, invoices, historicalInvoices, customBudgets, nowYear, dataYear, nowMonth, factureSeasonal]);

  const trendData = useMemo(() => allMonths.slice(-12).map(m => ({
    m: m.slice(5),
    real: seriesStats.reduce((a, s) => a + (s.monthly?.[`${dataYear}-${m.slice(5)}`] || 0), 0),
    budget: seriesStats.reduce((a, s) => a + s.avg, 0),
  })), [allMonths, seriesStats, dataYear]);
  const seasonalRisks = useMemo(() => computeSeasonalRisks(seriesStats, invoices, nowMonth), [seriesStats, invoices, nowMonth]);
  const ecart = totalRealized - totalBudget;
  const consumptionRate = totalBudget > 0 ? (totalRealized / totalBudget) * 100 : 0;
  const exceededCount = seriesStats.filter(s => s.exceeded).length;
  const handleToggleFlag = useCallback((name) => {
    setFlaggedSuppliers(prev => {
      const next = new Set(prev);
      if (next.has(name)) next.delete(name); else next.add(name);
      return next;
    });
  }, []);
  let tabs;
  if (budgetContextReady) {
    tabs = isErpBudget
      ? erpTabOrder.map(id => BUDGET_TABS.find(t => t.id === id)).filter(Boolean)
      : BUDGET_TABS.filter(t => !SERIES_ANALYSIS_TABS.has(t.id));
  } else {
    tabs = [];
  }

  useEffect(() => {
    if (!budgetContextReady) return;
    if (isErpBudget && (tab === "serie" || tab === "commandes")) setTab("suivi");
    if (!isErpBudget && SERIES_ANALYSIS_TABS.has(tab)) setTab("suivi");
  }, [budgetContextReady, isErpBudget, tab]);

  return {
    adminTenantId,
    adminTenants,
    allMonths,
    allTenantInvoices,
    budgetConnectorId,
    budgetConnectors,
    budgetContextReady,
    budgetRisks,
    commandes,
    commandBudgetSeries,
    connectorsLoading,
    consumptionRate,
    customBudgets,
    ecart,
    exceededCount,
    flaggedSuppliers,
    handleSelectTenant,
    handleToggleFlag,
    historicalInvoices,
    invoices,
    isEngineAdmin,
    isErpBudget,
    needsBudgetConnectorSelection,
    selectedSeries,
    selectedTenantId,
    selectedTenantName,
    seriesBudgetInput,
    seriesStats,
    seasonalRisks,
    setBudgetConnectorId,
    setCustomBudgets,
    setSelectedSeries,
    setSeriesBudgetInput,
    setTab,
    showGlobalDashboard,
    tab,
    tabs,
    totalBudget,
    totalRealized,
    trendData,
  };
}
