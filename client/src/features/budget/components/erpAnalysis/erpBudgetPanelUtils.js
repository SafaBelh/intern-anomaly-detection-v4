import { COLORS } from "@/constants/colors";
import { cleanDisplayText } from "@/features/budget/utils/budgetHelpers";

export const C = COLORS;
export const MONO = "'JetBrains Mono',monospace";
export const ERP_BUDGET_TARGETS = [
  { id: "TODAY", label: "Aujourd'hui" },
  { id: "END_OF_MONTH", label: "Fin du mois" },
  { id: "END_OF_YEAR", label: "Fin d'année" },
  { id: "CUSTOM", label: "Date…" },
];
export const ERP_BUDGET_STATUS = {
  ok: { label: "OK", color: C.success },
  warning: { label: "Attention", color: C.warning },
  exceeded: { label: "Dépassé", color: C.red },
  forecast_exceeded: { label: "Dépassement prévu", color: C.red },
};
export const erpIso = (d) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
export const erpFmt = (v) => (v == null || Number.isNaN(Number(v)) ? "—" : Number(v).toLocaleString("fr-FR", { maximumFractionDigits: 0 }));
export const num = (v) => (typeof v === "number" ? v : Number(v) || 0);
const amountFromKind = (kind) => kind && typeof kind === "object" ? num(kind.totalInPeriod) : num(kind);
const projectedFromKind = (kind, target = "projectedAtTarget") => kind && typeof kind === "object" ? num(kind[target]) : 0;
export const supplierLabelFromDetail = (detail = {}) => cleanDisplayText(detail.supplierName || detail.supplier || "");
const detailsFromAnalysisPointer = (row) => ({
  COMMANDE: [
    ...(Array.isArray(row?.engage?.details) ? row.engage.details : []),
    ...(Array.isArray(row?.engageFerme?.details) ? row.engageFerme.details : []),
  ],
  FACTURE_EN_COURS: Array.isArray(row?.factureEnCours?.details) ? row.factureEnCours.details : [],
  FACTURE: Array.isArray(row?.liquide?.details) ? row.liquide.details : [],
});
export const normalizeErpBudgetPointer = (row = {}) => {
  const synthese = row.synthese || {};
  const forecast = row.forecast || {};
  const allocated = num(row.allocated ?? row.budgetAllocated);
  const engage = num(synthese.engageTotal ?? synthese.openEngage ?? amountFromKind(row.engage));
  const liquide = num(synthese.liquide ?? amountFromKind(row.liquide));
  const factureEnCours = num(synthese.factureEnCours ?? amountFromKind(row.factureEnCours));
  let remaining;
  if (row.remaining == null) {
    remaining = synthese.remaining == null ? allocated - liquide : num(synthese.remaining);
  } else {
    remaining = num(row.remaining);
  }
  const disponibleProjete = synthese.disponibleProjete == null
    ? allocated - Math.max(engage, liquide + factureEnCours)
    : num(synthese.disponibleProjete);
  const projectedEngageAtTargetDate = num(forecast.projectedEngageAtTarget ?? projectedFromKind(row.engage));
  const projectedLiquideAtTargetDate = num(forecast.projectedLiquideAtTarget ?? projectedFromKind(row.liquide));
  const projectedFactureEnCoursAtTargetDate = num(forecast.projectedFactureEnCoursAtTarget ?? projectedFromKind(row.factureEnCours));
  const projectedAtTargetDate = num(
    forecast.projectedExposureAtTarget
      ?? row.projectedAtTargetDate
      ?? (projectedLiquideAtTargetDate + engage + factureEnCours),
  );
  let consumptionRate;
  if (synthese.consumptionRate == null) {
    consumptionRate = allocated > 0 ? Math.round((liquide / allocated) * 10000) / 100 : 0;
  } else {
    consumptionRate = num(synthese.consumptionRate);
  }
  const currentStatus = synthese.currentStatus || synthese.status || row.status || "ok";
  const forecastStatus = synthese.forecastStatus || forecast.riskStatus || "ok";
  let displayStatus = currentStatus;
  if (currentStatus === "exceeded") displayStatus = "exceeded";
  else if (forecastStatus === "exceeded") displayStatus = "forecast_exceeded";
  return {
    ...row,
    axisKey: cleanDisplayText(row.axisKey),
    label: cleanDisplayText(row.label || row.connectorName || ""),
    budgetAllocated: allocated,
    allocated,
    consumedToDate: liquide,
    engage,
    liquide,
    factureEnCours,
    remaining,
    disponibleProjete,
    engageAnalysis: row.engage || {},
    engageFermeAnalysis: row.engageFerme || {},
    liquideAnalysis: row.liquide || {},
    factureEnCoursAnalysis: row.factureEnCours || {},
    projectedAtTargetDate,
    projectedEngageAtTargetDate,
    projectedLiquideAtTargetDate,
    projectedFactureEnCoursAtTargetDate,
    consumptionRate,
    currentStatus,
    forecastStatus,
    status: currentStatus,
    displayStatus,
    estimatedThresholdReachDate: forecast.estimatedThresholdReachDate || row.estimatedThresholdReachDate || null,
    seasonality: row.liquide?.seasonalitySource || row.engage?.seasonalitySource || row.factureEnCours?.seasonalitySource || "none",
    consumedByKind: { COMMANDE: engage, FACTURE_EN_COURS: factureEnCours, FACTURE: liquide },
    details: detailsFromAnalysisPointer(row),
  };
};
