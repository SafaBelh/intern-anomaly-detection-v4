import {
  bestSeriesDisplayName,
  canonicalBudgetPointerKey,
  cleanDisplayText,
  DATA_YEAR,
  displayNameFromDimensions,
  formatCurrency,
} from "@/features/budget/utils/budgetHelpers";

export const BUDGET_TABS = [
  { id: "suivi", label: "Suivi budgétaire" },
  { id: "alertes", label: "Alertes" },
  { id: "serie", label: "Analyse par série" },
  { id: "simulation", label: "Simulation budget" },
  { id: "commandes", label: "Budget Commandes" },
  { id: "engage", label: "Engagé" },
  { id: "factureEnCours", label: "Facture en cours" },
  { id: "liquide", label: "Liquidé" },
  { id: "synthese", label: "Synthèse globale" },
  { id: "previsions", label: "Prévisions" },
  { id: "facture-analyse", label: "Analyse budget facture" },
  { id: "commande-analyse", label: "Analyse budget commande" },
];

export const ANALYSIS_TABS = new Set(["engage", "factureEnCours", "liquide", "synthese", "previsions"]);
export const SERIES_ANALYSIS_TABS = new Set(["facture-analyse", "commande-analyse"]);

export const rowsFromResponse = (response) => {
  if (Array.isArray(response)) return response;
  return response?.rows || response?.items || response?.content || response?.series || [];
};

export const budgetConnectorIdOf = (connector) => connector?.connectorId || connector?.id || "";

export const numberFrom = (...values) => {
  for (const value of values) {
    if (value == null || value === "") continue;
    const parsed = Number(value);
    if (Number.isFinite(parsed)) return parsed;
  }
  return 0;
};

const amountFromAnalysisKind = (kind) => kind && typeof kind === "object" ? numberFrom(kind.totalInPeriod) : numberFrom(kind);
const projectedFromAnalysisKind = (kind, key = "projectedAtFiscalEnd") => kind && typeof kind === "object" ? numberFrom(kind[key]) : 0;

const analysisPointerName = (pointer = {}) => cleanDisplayText(
  pointer.axisKey || displayNameFromDimensions(pointer.dimensions) || pointer.groupKey || pointer.label || "Pointeur",
);

export const analysisPointerLookupKeys = (pointer = {}) => {
  const keys = [pointer.axisKey, pointer.groupKey, pointer.displayName, pointer.label, displayNameFromDimensions(pointer.dimensions)]
    .map((key) => canonicalBudgetPointerKey(key))
    .filter(Boolean);
  return [...new Set(keys)];
};

function currentExceededFor({ disponibleProjete, remaining, synthese }) {
  return synthese.depassementReel === true || synthese.depassementEngagement === true
    || synthese.currentStatus === "exceeded" || remaining < 0 || disponibleProjete < 0;
}

function forecastExceededFor({ budget, forecast, projected, synthese }) {
  return forecast.depassementProjete === true || forecast.depassementProjeteFinExercice === true
    || synthese.depassementProjete === true || forecast.riskStatus === "exceeded"
    || synthese.forecastStatus === "exceeded" || (budget > 0 && projected > budget);
}

function riskTypeText({ abnormalKinds, currentExceeded, disponibleProjete, forecastExceeded, synthese }) {
  if (currentExceeded) return (synthese.depassementEngagement || disponibleProjete < 0) ? "Dépassement d'engagement" : "Budget dépassé";
  if (forecastExceeded && abnormalKinds.length > 0) return "Dépassement prévu + rythme anormal";
  if (forecastExceeded) return "Dépassement prévu";
  return "Rythme anormal";
}

function forecastExplanation({ budget, forecast, projected }) {
  const defaultForecastExplanation = `Projection ${formatCurrency(projected)} pour un budget de ${formatCurrency(budget)}.`;
  if (!forecast.riskMessage) return defaultForecastExplanation;
  return forecast.riskMessage.startsWith("Aucun") ? defaultForecastExplanation : forecast.riskMessage;
}

function riskExplanation({ consumed, currentExceeded, disponibleProjete, engage, factureEnCours, forecast, forecastExceeded, name, budget, projected, rhythmText }) {
  if (currentExceeded) {
    return `Le pointeur ${name} dépasse son enveloppe actuelle : liquidé ${formatCurrency(consumed)}, engagé ${formatCurrency(engage)}, facture en cours ${formatCurrency(factureEnCours)}, disponible projeté ${formatCurrency(disponibleProjete)}.`;
  }
  if (forecastExceeded) {
    const rhythmSuffix = rhythmText ? ` ${rhythmText}` : "";
    return `${forecastExplanation({ budget, forecast, projected })}${rhythmSuffix}`;
  }
  return rhythmText;
}

function buildBudgetRisk(pointer) {
  const synthese = pointer.synthese || {};
  const forecast = pointer.forecast || {};
  const budget = numberFrom(pointer.allocated, pointer.budgetAllocated);
  const consumed = numberFrom(synthese.liquide, amountFromAnalysisKind(pointer.liquide));
  const engage = numberFrom(synthese.engageTotal, synthese.openEngage, amountFromAnalysisKind(pointer.engage));
  const factureEnCours = numberFrom(synthese.factureEnCours, amountFromAnalysisKind(pointer.factureEnCours));
  const remaining = synthese.remaining == null ? budget - consumed : numberFrom(synthese.remaining);
  const disponibleProjete = synthese.disponibleProjete == null
    ? budget - Math.max(engage, consumed + factureEnCours)
    : numberFrom(synthese.disponibleProjete);
  const projected = numberFrom(
    forecast.projectedExposureAtFiscalEnd,
    forecast.projectedExposureAtTarget,
    numberFrom(forecast.projectedLiquideAtFiscalEnd, forecast.projectedLiquideAtTarget, projectedFromAnalysisKind(pointer.liquide)) + engage + factureEnCours,
  );
  const currentExceeded = currentExceededFor({ disponibleProjete, remaining, synthese });
  const forecastExceeded = forecastExceededFor({ budget, forecast, projected, synthese });
  const abnormalKinds = [
    ["Engagé", pointer.engage],
    ["Facture en cours", pointer.factureEnCours],
    ["Liquidé", pointer.liquide],
  ].filter(([, kind]) => kind?.paceStatus === "anormal");
  if (!currentExceeded && !forecastExceeded && abnormalKinds.length === 0) return null;

  const name = analysisPointerName(pointer);
  const rhythmText = abnormalKinds
    .map(([label, kind]) => `${label}: ${kind.paceMessage || "rythme supérieur à l'historique"}`)
    .join(" ");
  return {
    name,
    severity: currentExceeded ? "CRITIQUE" : "ALERTE",
    typeText: riskTypeText({ abnormalKinds, currentExceeded, disponibleProjete, forecastExceeded, synthese }),
    explanation: riskExplanation({ consumed, currentExceeded, disponibleProjete, engage, factureEnCours, forecast, forecastExceeded, name, budget, projected, rhythmText }),
    consumed,
    budget,
    projected,
    remaining,
    factureEnCours,
    engage,
    disponibleProjete,
    thresholdDate: forecast.estimatedThresholdReachDate || null,
  };
}

export const buildBudgetRisksFromAnalysis = (analysis) => {
  const pointers = Array.isArray(analysis?.pointers) ? analysis.pointers : [];
  return pointers.map(buildBudgetRisk).filter(Boolean).sort((a, b) => {
    const order = { CRITIQUE: 0, ALERTE: 1, OK: 2 };
    return (order[a.severity] - order[b.severity]) || ((b.projected || 0) - (a.projected || 0));
  });
};

const monthIndexOf = (monthLike) => {
  if (typeof monthLike?.month === "number") return monthLike.month - 1;
  const value = String(monthLike?.month ?? monthLike ?? "");
  const month = value.length >= 7 ? Number(value.slice(5, 7)) : Number(value);
  return Number.isFinite(month) ? month - 1 : -1;
};

const monthlyActualFromSeries = (series) => {
  if (Array.isArray(series.monthlyActual) || Array.isArray(series.monthly_actual)) {
    return (series.monthlyActual || series.monthly_actual).map((value) => Number(value || 0));
  }
  const values = Array.from({ length: 12 }, () => 0);
  (series.monthlyBehavior || series.monthly_behavior || series.monthly || []).forEach((monthRow) => {
    const index = monthIndexOf(monthRow);
    if (index >= 0 && index < 12) values[index] = numberFrom(monthRow.currentAmount, monthRow.amount, monthRow.actual, monthRow.realized, monthRow.total);
  });
  return values;
};

const monthlyProfileFromSeries = (series) => {
  const profile = series.monthlyProfile || series.monthly_profile;
  if (Array.isArray(profile)) return profile.map((value) => Number(value || 0));
  const monthlyMu = series.monthlyMu || series.monthly_mu || {};
  const mu = numberFrom(series.mu, series.average, series.avg);
  return Array.from({ length: 12 }, (_, index) => numberFrom(monthlyMu[index + 1], monthlyMu[String(index + 1)], mu));
};

export const normalizeFactureBudgetSeries = (series) => {
  const monthlyActual = monthlyActualFromSeries(series);
  const seasonalProfile = monthlyProfileFromSeries(series);
  const currentYearTotal = numberFrom(series.currentYearTotal, series.total, series.realisedYtd, series.realizedYtd, series.consumedToDate, monthlyActual.reduce((sum, value) => sum + value, 0));
  const annualBudget = numberFrom(series.budgetAllocated, series.annualBudget, series.budget, series.autoAnnualBudget, currentYearTotal);
  const fallbackName = [series.supplier || series.supplierName, series.label || series.articleName].filter(Boolean).join(" — ");
  const name = bestSeriesDisplayName(series) || cleanDisplayText(fallbackName) || "Série";
  const monthly = Object.fromEntries(monthlyActual.map((value, index) => [`${DATA_YEAR}-${String(index + 1).padStart(2, "0")}`, value]));
  return {
    ...series,
    name,
    monthly,
    monthlyActual,
    seasonalProfile,
    currentYearTotal,
    annualBudget,
    autoAnnualBudget: annualBudget,
    avg: annualBudget / 12,
    projectedYearTotal: numberFrom(series.projectedAtFiscalEnd, series.projection, series.projectedYearTotal, currentYearTotal),
    historicalPattern: seasonalProfile,
    exceeded: annualBudget > 0 && numberFrom(series.projectedAtFiscalEnd, series.projection, series.projectedYearTotal, currentYearTotal) > annualBudget,
  };
};

export const erpTabOrder = ["suivi", "alertes", "engage", "factureEnCours", "liquide", "synthese", "previsions", "facture-analyse", "commande-analyse", "simulation"];
