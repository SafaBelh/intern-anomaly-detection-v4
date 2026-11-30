export const cx = (...cls) => cls.filter(Boolean).join(" ");

export const SUBSCORE_DEFS = [
  { id: "amount", label: "Stabilité des montants", short: "Montants", hint: "1/(1+CV robuste) — MAD/médiane" },
  { id: "rhythm", label: "Régularité du rythme", short: "Rythme", hint: "1/(1+CV des écarts)" },
  { id: "support", label: "Profondeur d'historique", short: "Historique", hint: "n/24 documents" },
  { id: "signal", label: "Signal prévisible", short: "Signal", hint: "autocorrélation mensuelle" },
  { id: "seasonality", label: "Saisonnalité", short: "Saison", hint: "force saisonnière (≥ 24 mois)" },
  { id: "stationarity", label: "Stationnarité", short: "Stabilité", hint: "niveau/variance stables" },
];

export const MONTHS_FR = ["J", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D"];
export const SEQ_RAMP = ["#fbe6e0", "#f6c6ba", "#efa393", "#e5715c", "#b23a29"];

export const seqColor = (t) => SEQ_RAMP[Math.max(0, Math.min(SEQ_RAMP.length - 1, Math.floor(t * SEQ_RAMP.length)))];

export function fmtNum(v, digits = 0) {
  if (v == null || Number.isNaN(v)) return "—";
  return Number(v).toLocaleString("fr-FR", { maximumFractionDigits: digits });
}

export function scoreTone(score) {
  if (score >= 70) return "excellent";
  if (score >= 55) return "good";
  if (score >= 40) return "medium";
  return "low";
}
