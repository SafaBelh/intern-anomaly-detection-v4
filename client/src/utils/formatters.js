import { COLORS } from "@/constants/colors";

export const toFiniteNumber = (value, fallback = 0) => {
  const number = Number(value);
  return Number.isFinite(number) ? number : fallback;
};

export const formatCompactEuro = (value) => {
  const amount = toFiniteNumber(value);
  if (amount >= 1e6) return `€${(amount / 1e6).toFixed(1)}M`;
  if (amount >= 1000) return `€${(amount / 1000).toFixed(0)}K`;
  return `€${amount}`;
};

export const formatEuro = (value) => `€${toFiniteNumber(value).toLocaleString("fr-FR")}`;

const formatFrenchAmount = (value) => toFiniteNumber(value).toLocaleString("fr-FR", {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
});

export function formatGroupLabel(value) {
  const raw = String(value || "—").replaceAll("Â·", "·").trim();
  if (!raw || raw === "—") return "—";

  const suffixParts = raw.split("·").map((part) => part.trim()).filter(Boolean);
  if (suffixParts.length > 1) {
    const readableSuffix = suffixParts.filter((part) => !part.includes("=") && !part.includes("|"));
    if (readableSuffix.length > 0) return readableSuffix.join(" · ");
  }

  const compact = raw
    .split("|")
    .map((part) => part.split("=").pop()?.trim())
    .filter(Boolean)
    .join(" · ");

  return compact || raw;
}

export function formatGroupDimensionLabel(value) {
  const raw = String(value || "—").replaceAll("Â·", "·").trim();
  if (!raw || raw === "—") return "—";

  const parts = raw
    .split("·")
    .flatMap((part) => part.split("|"))
    .map((part) => part.trim())
    .filter(Boolean);

  return [...new Set(parts)].join(" · ") || raw;
}

export function formatAlertMessage(message) {
  const text = String(message || "Alerte").trim();
  const signedNumber = String.raw`(-?[\d.,]+)`;
  // detect.py emits "amount X is below limit Y (...)" or "amount X exceeds limit Y (...)"; seasonal
  // series append " — moyenne du mois (saisonnalité)" after the normal value.
  const amountLimit = new RegExp(String.raw`^amount\s+${signedNumber}\s+(is\s+below|is\s+above|exceeds)\s+limit\s+${signedNumber}\s+\(normal\s+${signedNumber}(\s+—[^,()]*(?:\([^,()]*\))?)?,\s*tolerance\s+${signedNumber}\s*%\)$`, "i").exec(text);
  if (amountLimit) {
    const [, amount, direction, limit, normal, seasonNote = "", tolerance] = amountLimit;
    const relation = /below/i.test(direction) ? "inférieur" : "supérieur";
    return `Montant ${formatFrenchAmount(amount)} € ${relation} au seuil ${formatFrenchAmount(limit)} € (normal ${formatFrenchAmount(normal)} €${seasonNote}, tolérance ${formatFrenchAmount(tolerance)} %)`;
  }

  return text
    .replace(/\bamount\b/gi, "montant")
    .replace(/\bis below limit\b/gi, "est inférieur au seuil")
    .replace(/\bis above limit\b/gi, "est supérieur au seuil")
    .replace(/\bnormal\b/gi, "normal")
    .replace(/\btolerance\b/gi, "tolérance");
}

export function normalizeStatsSummary(stats = {}) {
  const invoicesCount = toFiniteNumber(stats.invoicesCount ?? stats.documentsCount ?? stats.totalInvoices);
  const anomaliesCount = toFiniteNumber(stats.anomaliesCount ?? stats.totalAnomalies);
  const totalInvoiceAmount = toFiniteNumber(stats.totalInvoiceAmount ?? stats.totalDocumentAmount);
  const anomalyInvoiceAmount = toFiniteNumber(stats.anomalyInvoiceAmount ?? stats.anomalyDocumentAmount);

  return {
    ...stats,
    invoicesCount,
    documentsCount: invoicesCount,
    totalInvoices: invoicesCount,
    anomaliesCount,
    totalAnomalies: anomaliesCount,
    totalInvoiceAmount,
    totalDocumentAmount: totalInvoiceAmount,
    anomalyInvoiceAmount,
    anomalyDocumentAmount: anomalyInvoiceAmount,
  };
}

export function normalizeAnomalyType(value) {
  const raw = String(value || "autre").trim();
  const key = raw.toUpperCase().replace(/[\s-]+/g, "_");
  if (["AMOUNT", "AMOUNT_SPIKE", "MONTANT"].includes(key)) return "montant";
  if (["DUPLICATE", "DOUBLON", "DOUBLONS"].includes(key)) return "doublon";
  if (["FREQUENCY", "FREQUENCE", "FRÉQUENCE", "RHYTHM", "RHYTHM_EXTRA"].includes(key)) return "rythme";
  if (["MISSING", "MISSING_DOCUMENT"].includes(key)) return "manquante";
  if (["VOLUME", "TOO_MANY"].includes(key)) return "volume";
  if (["SEASONAL", "SEASONAL_SPIKE", "SAISONNALITE", "SAISONNALITÉ"].includes(key)) return "saisonnalité";
  return raw.toLowerCase().replaceAll("_", " ");
}

export function normalizeSeverity(severity) {
  const key = String(severity || "info").trim().toUpperCase();
  if (key === "CRITIQUE" || key === "CRITICAL") return "critical";
  if (key === "ALERTE" || key === "WARNING" || key === "WARN") return "warning";
  return "info";
}

export function formatSeverityLabel(severity) {
  const normalized = normalizeSeverity(severity);
  if (normalized === "critical") return "critique";
  if (normalized === "warning") return "alerte";
  return "info";
}

export function isReadAlertStatus(status) {
  const key = String(status || "").trim().toUpperCase();
  return ["CONFIRMED", "REJECTED", "IGNORED", "READ", "RESOLVED"].includes(key);
}

export function formatDateTime(value, options) {
  const formatOptions = options || { dateStyle: "short", timeStyle: "short" };
  const raw = value == null ? "" : String(value).trim();
  if (!raw) return "—";

  if (/^\d{4}-\d{2}-\d{2}$/.test(raw)) {
    const [year, month, day] = raw.split("-").map(Number);
    return new Date(year, month - 1, day).toLocaleDateString("fr-FR", {
      dateStyle: formatOptions.dateStyle || "short",
    });
  }

  const date = new Date(raw);
  if (Number.isNaN(date.getTime())) return "—";
  return date.toLocaleString("fr-FR", formatOptions);
}

export function formatAnomalyScore(score) {
  if (score == null || score === "") return "—";
  const value = toFiniteNumber(score, Number.NaN);
  if (!Number.isFinite(value)) return "—";
  const normalized = value <= 1 ? value * 100 : value;
  return normalized.toFixed(0);
}

/** Maps backend/UI severity labels to the shared status colors. */
export const severityColor = (severity) => {
  const normalized = normalizeSeverity(severity);
  if (normalized === "critical") return COLORS.red;
  if (normalized === "warning") return COLORS.warning;
  return COLORS.success;
};
