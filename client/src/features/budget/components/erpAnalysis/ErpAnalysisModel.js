import { Clock, Database, Layers } from "lucide-react";
import styles from "./ErpAnalysisTabs.module.css";

export const BUDGET_COLORS = {
  red: "#D94F3D", success: "#22C55E", warning: "#F59E0B", info: "#3B82F6",
  purple: "#8B5CF6", teal: "#14B8A6",
  grey900: "#18191C", grey700: "#3D4149", grey600: "#525761", grey500: "#6E7480",
  grey400: "#9CA1AB", grey300: "#C5C9D1", grey200: "#E2E4E9", grey100: "#F1F2F5",
  glass: "rgba(255,255,255,.72)", glassBd: "rgba(255,255,255,.85)",
};
export const MONTHS_FR = ["Jan", "Fév", "Mar", "Avr", "Mai", "Juin", "Juil", "Aoû", "Sep", "Oct", "Nov", "Déc"];
export const TARGETS = [
  { id: "TODAY", label: "Aujourd'hui" },
  { id: "END_OF_MONTH", label: "Fin du mois" },
  { id: "END_OF_YEAR", label: "Fin d'exercice" },
  { id: "CUSTOM", label: "Date…" },
];
export const RISK_META = {
  ok: { label: "OK", color: "#22C55E" },
  warning: { label: "Attention", color: "#F59E0B" },
  exceeded: { label: "Dépassé", color: "#D94F3D" },
};
export const FORECAST_META = {
  ok: { label: "OK", color: "#22C55E" },
  warning: { label: "À surveiller", color: "#F59E0B" },
  exceeded: { label: "Dépassement prévu", color: "#D94F3D" },
};
export const PACE_META = {
  normal: { label: "Conforme", color: "#22C55E" },
  anormal: { label: "Rythme anormal", color: "#D94F3D" },
  insuffisant: { label: "Hist. insuffisant", color: "#9CA1AB" },
};
export const KIND_META = {
  engage: { title: "Engagé", color: "#3B82F6", Icon: Layers, docTitle: "Dernières commandes" },
  factureEnCours: { title: "Facture en cours", color: "#F59E0B", Icon: Clock, docTitle: "Dernières factures non validées" },
  liquide: { title: "Liquidé", color: "#D94F3D", Icon: Database, docTitle: "Dernières factures" },
};
export const KIND_TOTAL_KEY = { engage: "engageTotal", factureEnCours: "factureEnCours", liquide: "liquide" };
export const KIND_PROJECTED_KEY = { engage: "projectedEngage", factureEnCours: "projectedFactureEnCours", liquide: "projectedLiquide" };
export const KIND_NOTE = {
  engage: "Engagé total = ouvert (commandes non livrées) + livré (livrées, pas encore facturées). Le disponible retient max(engagé, liquidé) pour ne jamais compter deux fois une commande déjà facturée.",
  factureEnCours: "Facture en cours : factures non finales (reçues, en cours de traitement).",
  liquide: "Liquidé : factures validées/comptabilisées (facture finale) — la dépense réelle.",
};
const budgetAnalysisCacheRef = { current: new Map() };
export const budgetAnalysisCache = {
  has: (key) => budgetAnalysisCacheRef.current.has(key),
  get: (key) => budgetAnalysisCacheRef.current.get(key),
  set: (key, value) => budgetAnalysisCacheRef.current.set(key, value),
};
export const clearBudgetAnalysisCache = () => { budgetAnalysisCacheRef.current = new Map(); };
export const fmt = v => (v == null || Number.isNaN(Number(v))) ? "—" : Number(v).toLocaleString("fr-FR", { maximumFractionDigits: 0 });
export const formatEuroAmount = v => v == null ? "—" : `${fmt(v)} €`;
export const fmtFrDate = s => (s && s.length >= 10) ? `${s.slice(8, 10)}/${s.slice(5, 7)}/${s.slice(0, 4)}` : "—";
export const resultDate = (result, key) => result?.[key] || (result?.connectors || []).find(connector => connector?.[key])?.[key] || "";
export const iso = d => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
export const monthLabel = m => `${MONTHS_FR[(m.month || 1) - 1]} ${String(m.year || "").slice(2)}`;
export const toneClass = color => {
  if (color === BUDGET_COLORS.red || color === "#D94F3D") return styles.toneRed;
  if (color === BUDGET_COLORS.success || color === "#22C55E") return styles.toneSuccess;
  if (color === BUDGET_COLORS.warning || color === "#F59E0B" || color === "#b45309") return styles.toneWarning;
  if (color === BUDGET_COLORS.info || color === "#3B82F6") return styles.toneInfo;
  if (color === BUDGET_COLORS.purple || color === "#8B5CF6") return styles.tonePurple;
  if (color === BUDGET_COLORS.teal || color === "#14B8A6") return styles.toneTeal;
  if (color === BUDGET_COLORS.grey400 || color === "#9CA1AB") return styles.toneGrey400;
  if (color === BUDGET_COLORS.grey600 || color === "#525761") return styles.toneGrey600;
  return styles.toneGrey;
};
export const barWidthClass = pct => styles[`bar${Math.max(0, Math.min(100, Math.round((Number(pct) || 0) / 5) * 5))}`] || styles.bar0;
