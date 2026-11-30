export function formatCurrency(value) {
  return value == null || value === "" ? "-" : new Intl.NumberFormat("fr-FR", { style: "currency", currency: "EUR", maximumFractionDigits: 0 }).format(Number(value));
}

export function severityColor(severity) {
  if (severity === "CRITIQUE") return "var(--anomaly-danger, #dc2626)";
  if (severity === "ALERTE") return "var(--anomaly-warning, #d97706)";
  return "var(--anomaly-success, #16a34a)";
}

export function labelForStatus(status) {
  const labels = {
    PENDING: "Pending",
    CONFIRMED: "Confirmed",
    REJECTED: "Rejected",
    IGNORED: "Ignored",
  };
  return labels[status] ?? status;
}
