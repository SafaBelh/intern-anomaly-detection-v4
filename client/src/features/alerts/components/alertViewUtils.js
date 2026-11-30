import { COLORS } from "@/constants/colors";

export const setCssVars = (vars) => (node) => {
  if (!node) return;
  Object.entries(vars).forEach(([key, value]) => {
    node.style.setProperty(key, value);
  });
};

const parseFrenchNumber = (value) => {
  const normalized = String(value || "").replace(/[\s\u00a0\u202f]/g, "").replace(",", ".");
  const number = Number(normalized);
  return Number.isFinite(number) ? number : 0;
};

const clampPct = (value) => Math.min(96, Math.max(4, value));

export const parseAmountAlert = (message) => {
  const text = String(message || "").trim();
  // Bound the input before matching: alert messages are short (< ~200 chars); capping
  // the length keeps the lazy groups from being a super-linear (ReDoS) backtracking risk.
  if (!text || text.length > 300) return null;
  // The optional "— moyenne du mois (saisonnalité)" note follows the normal value on seasonal series.
  const match = /^Montant\s+(.+?)\s€\s+(.+?)\s+au seuil\s+(.+?)\s€\s+\(normal\s+(.+?)\s€(?:\s+—[^,()]*(?:\([^,()]*\))?)?,\s*tolérance\s+(.+?)\s%\)$/i.exec(text);
  if (!match) return null;

  const [, amount, relation, threshold, normal, tolerance] = match;
  const amountValue = parseFrenchNumber(amount);
  const thresholdValue = parseFrenchNumber(threshold);
  const normalValue = parseFrenchNumber(normal);
  const max = Math.max(amountValue, thresholdValue, normalValue, 1);
  const markerPct = clampPct((amountValue / max) * 100);
  const thresholdPct = clampPct((thresholdValue / max) * 100);
  const normalPct = clampPct((normalValue / max) * 100);
  const zoneStart = Math.min(thresholdPct, normalPct);
  const zoneEnd = Math.max(thresholdPct, normalPct);

  return {
    amount,
    relation,
    threshold,
    normal,
    tolerance,
    markerPct,
    thresholdPct,
    normalPct,
    zoneStart,
    zoneEnd,
  };
};

export const alertSeverityLabel = (severityValue) => {
  if (severityValue === "critical") return "Critique";
  if (severityValue === "warning") return "Attention";
  return "Info";
};

export const alertStatusMeta = (status) => {
  if (status === "en_attente") return { label: "En attente", color: COLORS.warning, bg: `${COLORS.warning}14` };
  if (status === "confirmée") return { label: "Confirmée", color: COLORS.success, bg: `${COLORS.success}14` };
  if (status === "rejetée") return { label: "Faux positif", color: COLORS.info, bg: `${COLORS.info}14` };
  if (status === "ignorée") return { label: "Ignorée", color: COLORS.grey500, bg: `${COLORS.grey500}14` };
  return { label: "Lue", color: COLORS.grey500, bg: `${COLORS.grey500}12` };
};

export const alertTypeMeta = (t) => {
  const k = String(t || "").toLowerCase();
  if (k === "amount" || k === "montant") return { label: "Montant", color: COLORS.red };
  if (k === "duplicate" || k === "doublon") return { label: "Doublon", color: COLORS.warning };
  if (k === "missing" || k === "manquante") return { label: "Manquante", color: COLORS.purple };
  if (k === "anomaly" || k === "anomalie" || k === "alerte") return { label: "Anomalie", color: COLORS.info };
  if (k.includes("order") || k.includes("volume") || k.includes("frequen") || k.includes("rythme") || k.includes("rhythm")) return { label: "Rythme", color: COLORS.info };
  if (k === "pipeline") return { label: "Pipeline", color: COLORS.teal };
  if (k === "system" || k === "systeme") return { label: "Système", color: COLORS.grey500 };
  return { label: t || "Anomalie", color: COLORS.info };
};
