import { CONNECTOR_LABELS } from "@/constants/uiConstants";
import { formatGroupDimensionLabel, normalizeAnomalyType } from "@/utils/formatters";

export const typeColor = (type) => {
  const normalized = normalizeAnomalyType(type);
  if (normalized === "montant") return "#fb7185";
  if (normalized === "doublon") return "#fbbf24";
  return "#60a5fa";
};

export const typeToneClass = (type) => {
  const normalized = normalizeAnomalyType(type);
  if (normalized === "montant") return "anm-type-amount";
  if (normalized === "doublon") return "anm-type-duplicate";
  return "anm-type-default";
};

export const scoreToneClass = (score) => {
  if (score >= 0.9) return "anm-score-critical";
  if (score >= 0.8) return "anm-score-warning";
  return "anm-score-info";
};

export const fmtAmount = (value) =>
  (value || 0).toLocaleString("fr-FR", { style: "currency", currency: "EUR" });

const cleanText = (value) => String(value ?? "").replaceAll("Â·", "·").replace(/\s+/g, " ").trim();

export const anomalySupplierLabel = (anomaly) =>
  formatGroupDimensionLabel(cleanText(anomaly?.groupKey || anomaly?.groupLabel || anomaly?.supplier || anomaly?.supplierName || anomaly?.invoiceSupplier || anomaly?.seriesSupplier || anomaly?.seriesName || anomaly?.supplier_code || "—"));

export const anomalyAmountLabel = (anomaly) =>
  anomaly?.anomalyType === "MISSING" ? "Facture manquante" : fmtAmount(anomaly?.actualAmount ?? anomaly?.amount);

export const severityOf = (anomaly) => {
  if (anomaly.severity) return String(anomaly.severity).toLowerCase();
  const score = anomaly.score ?? anomaly.anomalyScore ?? 0;
  if (score >= 0.9) return "critical";
  if (score >= 0.8) return "warning";
  return "info";
};

export const friendlyType = (type) => {
  const normalized = normalizeAnomalyType(type);
  if (normalized === "montant") return "Montant";
  if (normalized === "doublon") return "Doublon";
  if (normalized === "rythme") return "Rythme";
  if (normalized === "manquante") return "Manquante";
  if (normalized === "volume") return "Volume";
  if (normalized === "saisonnalité") return "Saisonnalité";
  return normalized || "Inconnu";
};

export const connectorLabel = (connectorId) => {
  if (!connectorId) return "Sans ERP";
  return CONNECTOR_LABELS[connectorId] || connectorId;
};
