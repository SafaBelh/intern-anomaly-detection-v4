import { BarChart2, Bell, FileText, GitBranch, TriangleAlert } from "lucide-react";
import { CHART_COLORS, COLORS } from "@/constants/colors";
import { formatGroupLabel, formatSeverityLabel, isReadAlertStatus, normalizeAnomalyType, normalizeSeverity, normalizeStatsSummary, severityColor as sharedSeverityColor, toFiniteNumber } from "@/utils/formatters";

export const TENANT_SECTIONS = [
  { id: "overview", label: "Vue générale", LucideComp: BarChart2 },
  { id: "factures", label: "Factures", LucideComp: FileText },
  { id: "anomalies", label: "Anomalies", LucideComp: TriangleAlert },
  { id: "pipelines", label: "Pipelines", LucideComp: GitBranch },
  { id: "alertes", label: "Alertes", LucideComp: Bell },
];

function severityColor(severity) {
  return sharedSeverityColor(severity);
}

function severityLabel(severity) {
  const value = formatSeverityLabel(severity);
  if (value === "critique") return "Critique";
  if (value === "alerte") return "Alerte";
  return "Info";
}

export function buildTenantDashboardData({ stats, charts, pipelines, monthlyTrend, tenantAlerts = [] }) {
  const normalizedStats = normalizeStatsSummary(stats || {});
  const invoiceCount = normalizedStats.invoicesCount;
  const anomalyCount = normalizedStats.anomaliesCount;
  const anomalyRate = invoiceCount ? anomalyCount / invoiceCount : 0;
  const totalAmount = normalizedStats.totalInvoiceAmount;
  const anomalyAmount = normalizedStats.anomalyInvoiceAmount;
  const normalizedAlerts = tenantAlerts.map((alert) => ({
    ...alert,
    severity: normalizeSeverity(alert.severity),
    read: alert.read === true || isReadAlertStatus(alert.status),
  }));
  const alertsTotal = normalizedAlerts.length || toFiniteNumber(charts?.alertsTotal);
  const criticalAlertsCount = normalizedAlerts.length
    ? normalizedAlerts.filter((alert) => alert.severity === "critical").length
    : toFiniteNumber(charts?.alertsCritical);
  const unreadAlertsCount = normalizedAlerts.length
    ? normalizedAlerts.filter((alert) => !alert.read).length
    : alertsTotal;
  const treatedAlertsCount = normalizedAlerts.length ? Math.max(0, alertsTotal - unreadAlertsCount) : 0;
  const activePipelines = pipelines.filter((pipeline) => pipeline.status === "actif" || pipeline.status === "ACTIVE");
  const anomTypeData = (normalizedStats.anomaliesByType ?? []).map((bucket, index) => {
    const count = toFiniteNumber(bucket.count);
    return {
      type: normalizeAnomalyType(bucket.type),
      count,
      pct: count / Math.max(1, anomalyCount),
      color: [COLORS.red, COLORS.warning, COLORS.info, COLORS.purple][index % 4],
    };
  });
  const groupData = (charts?.groupBreakdown ?? []).map((group) => ({
    name: formatGroupLabel(group.name),
    total: toFiniteNumber(group.total),
    anomalies: toFiniteNumber(group.anomalies),
    amount: toFiniteNumber(group.amount),
    anomalyAmount: toFiniteNumber(group.anomalyAmount),
    rate: toFiniteNumber(group.rate),
  }));
  const groupsCount = toFiniteNumber(charts?.groupCount);
  const topGroupsByAnomaly = [...groupData].sort((a, b) => b.anomalies - a.anomalies).slice(0, 6);
  const buckets = charts?.amountDistribution ?? [];
  const scatterAll = charts?.scatter ?? [];
  const normalScatter = scatterAll.filter((item) => !item.isAnomaly);
  const anomalyScatter = scatterAll.filter((item) => item.isAnomaly);
  const radarData = charts?.pipelineRadar ?? [];
  const radarPipelines = charts?.radarPipelines ?? [];
  const composedData = monthlyTrend.map((item) => ({
    ...item,
    normalAmt: Math.max(0, Math.round(toFiniteNumber(item.amount) - toFiniteNumber(item.anomalyAmount))),
    anomalyAmt: Math.round(toFiniteNumber(item.anomalyAmount)),
  }));
  const sevData = (charts?.alertsBySeverity ?? []).map((item) => ({
    s: severityLabel(item.type),
    c: toFiniteNumber(item.count),
    color: severityColor(item.type),
  }));
  const alertTypeData = (charts?.alertsByType ?? []).map((item, index) => ({
    type: normalizeAnomalyType(item.type),
    count: toFiniteNumber(item.count),
    color: CHART_COLORS[index % CHART_COLORS.length],
  }));

  return {
    invoiceCount,
    anomalyCount,
    anomalyRate,
    totalAmount,
    anomalyAmount,
    alertsTotal,
    criticalAlertsCount,
    unreadAlertsCount,
    treatedAlertsCount,
    activePipelines,
    anomTypeData,
    groupData,
    groupsCount,
    topGroupsByAnomaly,
    buckets,
    normalScatter,
    anomalyScatter,
    radarData,
    radarPipelines,
    composedData,
    sevData,
    alertTypeData,
  };
}
