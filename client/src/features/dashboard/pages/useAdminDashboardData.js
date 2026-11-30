import { useEffect, useMemo, useState } from "react";
import { COLORS, CHART_COLORS } from "@/constants/colors";
import { ADMIN_PIPELINE_STATUS_DEFS, ADMIN_RADAR_METRICS } from "@/constants/uiConstants";
import { getAdminAlerts, getAdminPipelines, getAdminStats } from "@/features/dashboard/api/DashboardApi";
import { setTenantsCache, setTenantStatsCache } from "@/features/tenants/model/tenantActions";
import { selectEnrichedTenants, selectTenantStatsById } from "@/features/tenants/model/tenantSelectors";
import { getTenantStats, getTenants } from "@/features/tenants/api/tenantsApi";
import { logError } from "@/shared/utils/logError";
import { useAppSelector } from "@/store/hooks";
import {
  formatAlertMessage,
  isReadAlertStatus,
  normalizeAnomalyType,
  normalizeSeverity,
  normalizeStatsSummary,
  toFiniteNumber,
} from "@/utils/formatters";

export function useAdminDashboardData() {
  const [apiStats, setApiStats] = useState(null);
  const enrichedTenants = useAppSelector(selectEnrichedTenants);
  const tenantStatsById = useAppSelector(selectTenantStatsById);
  const tenants = enrichedTenants;
  const [allPipelines, setAllPipelines] = useState([]);
  const [allAlerts, setAllAlerts] = useState([]);

  useEffect(() => {
    Promise.all([
      getTenants({ size: 500 }).catch(() => ({ content: [] })),
      getAdminStats().catch(() => null),
      getAdminPipelines({ size: 100 }).catch(() => ({ content: [] })),
      getAdminAlerts({ size: 100 }).catch(() => ({ content: [] })),
    ]).then(async ([tenantsRes, stats, pipelinesRes, alertsRes]) => {
      const tenantRows = tenantsRes?.content ?? [];
      setTenantsCache(tenantRows);
      await Promise.all(tenantRows.map(async (tenant) => {
        try {
          const tenantStats = await getTenantStats(tenant.id);
          setTenantStatsCache(tenant.id, tenantStats);
        } catch (error) {
          logError("adminDashboard.loadTenantStats", error);
        }
      }));
      const pipelines = (pipelinesRes?.content ?? []).map((pipeline) => {
        const processed = toFiniteNumber(
          pipeline.documentCount
            ?? pipeline.invoicesProcessed
            ?? pipeline.lastRunStats?.documentsImported
            ?? pipeline.lastRunStats?.invoicesImported
            ?? pipeline.lastRunStats?.processedCount
            ?? pipeline.lastRunStats?.importedCount,
        );
        const anomalies = toFiniteNumber(
          pipeline.currentAnomalyCount
            ?? pipeline.lastRunStats?.anomaliesDetected
            ?? pipeline.lastRunStats?.anomalyCount
            ?? pipeline.anomalyCount,
        );
        let status = (pipeline.status || "paused").toLowerCase();
        if (pipeline.status === "ACTIVE") status = "actif";
        else if (pipeline.status === "DRAFT") status = "draft";
        return {
          ...pipeline,
          status,
          invoicesProcessed: processed,
          currentAnomalyCount: anomalies,
          anomalyRate: processed > 0 ? anomalies / processed : 0,
          connector: pipeline.connector || pipeline.connectorName || pipeline.sourceType || pipeline.connectorId || "Aucun",
          freq: pipeline.freq || pipeline.frequency || "Manuel",
          lastRun: pipeline.lastRun || pipeline.lastRunAt || pipeline.lastRunStats?.finishedAt || pipeline.lastRunStats?.startedAt || null,
        };
      });
      const alerts = (alertsRes?.content ?? []).map((alert) => ({
        ...alert,
        timestamp: alert.timestamp || alert.detectedAt || alert.createdAt || alert.detectionDate,
        severity: normalizeSeverity(alert.severity),
        type: normalizeAnomalyType(alert.type || alert.anomalyType),
        message: formatAlertMessage(alert.message || alert.explanation || "Alerte"),
        read: alert.read === true || isReadAlertStatus(alert.status),
      }));
      setApiStats(stats ? normalizeStatsSummary(stats) : null);
      setAllPipelines(pipelines);
      setAllAlerts(alerts);
    }).catch((error) => logError("adminDashboard.load", error));
  }, []);

  const totalInvoiceCount = toFiniteNumber(apiStats?.invoicesCount ?? apiStats?.totalInvoices);
  const totalAnomalyCount = toFiniteNumber(apiStats?.anomaliesCount ?? apiStats?.totalAnomalies);
  const overallAnomalyRate = totalInvoiceCount ? ((totalAnomalyCount / totalInvoiceCount) * 100).toFixed(2) : 0;
  const activePipelineCount = apiStats?.activePipelinesCount ?? allPipelines.filter((pipeline) => pipeline.status === "actif").length;
  const alertsByStatus = apiStats?.alertsByStatus ?? {};
  const criticalAlerts = toFiniteNumber(alertsByStatus.CRITICAL ?? alertsByStatus.CRITIQUE ?? allAlerts.filter((alert) => alert.severity === "critical").length);
  const unreadAlerts = toFiniteNumber(alertsByStatus.UNREAD ?? allAlerts.filter((alert) => !alert.read && !isReadAlertStatus(alert.status)).length);
  const totalInvoiceAmount = toFiniteNumber(apiStats?.totalInvoiceAmount ?? apiStats?.totalDocumentAmount);
  const storageModeDist = useMemo(() => {
    const modes = { "Base partagée": 0, "Base isolée": 0 };
    tenants.forEach((tenant) => {
      const mode = tenant.storage === "dedicated" || tenant.storage === "isolated" ? "Base isolée" : "Base partagée";
      modes[mode] = (modes[mode] || 0) + 1;
    });
    return Object.entries(modes).map(([mode, count], index) => ({
      mode,
      count,
      color: CHART_COLORS[index % CHART_COLORS.length],
    }));
  }, [tenants]);
  const invoiceVolumeData = enrichedTenants
    .map((tenant) => {
      const tenantStats = normalizeStatsSummary(tenantStatsById[tenant.id] || {});
      return {
        name: tenant.name,
        amount: tenantStats.totalInvoiceAmount,
        color: tenant.color,
      };
    })
    .sort((a, b) => b.amount - a.amount);
  const monthlyTrend = useMemo(
    () => (apiStats?.monthlyTrend ?? []).map((bucket) => ({
      m: bucket.month,
      total: toFiniteNumber(bucket.total),
      anomalies: toFiniteNumber(bucket.anomalies),
      amount: toFiniteNumber(bucket.amount),
    })),
    [apiStats],
  );
  const anomTypeData = useMemo(
    () => (apiStats?.anomaliesByType ?? []).map((bucket, index) => ({
      type: normalizeAnomalyType(bucket.type),
      count: toFiniteNumber(bucket.count),
      color: [COLORS.red, COLORS.warning, COLORS.info, COLORS.purple][index % 4],
    })),
    [apiStats],
  );
  const clientAnomalyData = useMemo(() => enrichedTenants.map((tenant) => {
    const tenantStats = normalizeStatsSummary(tenantStatsById[tenant.id] || {});
    const invoiceCount = tenantStats.invoicesCount || tenant.invoiceCount || 0;
    const anomalyCount = tenantStats.anomaliesCount || tenant.anomalyCount || 0;
    return {
      name: tenant.name.slice(0, 10),
      rate: invoiceCount ? Number.parseFloat(((anomalyCount / invoiceCount) * 100).toFixed(2)) : 0,
      invoices: invoiceCount,
      color: tenant.color,
      plan: tenant.role || "unknown",
      type: tenant.role || "unknown",
    };
  }), [enrichedTenants, tenantStatsById]);
  const pipelineStatusData = ADMIN_PIPELINE_STATUS_DEFS.map((def) => ({
    status: def.status,
    count: allPipelines.filter((pipeline) => def.matches.includes(pipeline.status)).length,
    color: COLORS[def.colorKey],
  }));
  const connData = useMemo(() => {
    const connMap = {};
    allPipelines.forEach((pipeline) => {
      const connector = pipeline.connector || pipeline.connectorId || "Aucun";
      connMap[connector] = (connMap[connector] || 0) + 1;
    });
    return Object.entries(connMap).map(([conn, count]) => ({
      conn: conn === "none" ? "Aucun" : conn,
      count,
    }));
  }, [allPipelines]);
  const recentAlerts = allAlerts.filter((alert) => alert.severity === "critical" || alert.severity === "warning").slice(0, 8);
  const tenantInvoiceCounts = useMemo(() => enrichedTenants.map((tenant) => toFiniteNumber(tenant.invoiceCount)), [enrichedTenants]);
  const tenantAnomalyCounts = useMemo(() => enrichedTenants.map((tenant) => toFiniteNumber(tenant.anomalyCount)), [enrichedTenants]);
  const maxInvoices = Math.max(...tenantInvoiceCounts, 1);
  const maxAnomalies = Math.max(...tenantAnomalyCounts, 1);
  const radarData = ADMIN_RADAR_METRICS.map((metric) => ({
    metric,
    ...Object.fromEntries(
      tenants.map((tenant, index) => {
        let value;
        if (metric === "Factures") value = Math.round((tenantInvoiceCounts[index] / maxInvoices) * 100);
        else if (metric === "Anomalies") value = Math.round((tenantAnomalyCounts[index] / maxAnomalies) * 100);
        else if (metric === "Pipelines") value = Math.min(100, allPipelines.filter((pipeline) => pipeline.tenantId === tenant.id).length * 25);
        else if (metric === "Alertes") value = Math.min(100, allAlerts.filter((alert) => alert.tenantId === tenant.id && !alert.read && !isReadAlertStatus(alert.status)).length * 10);
        else value = Math.round(toFiniteNumber(tenant.anomalyRate) * 100);
        return [tenant.name.slice(0, 8), value];
      }),
    ),
  }));
  const composedData = monthlyTrend.map((trend) => ({
    ...trend,
    rate: toFiniteNumber(trend.total) ? Number.parseFloat(((toFiniteNumber(trend.anomalies) / toFiniteNumber(trend.total)) * 100).toFixed(2)) : 0,
  }));
  const scatterData = enrichedTenants.map((tenant) => ({
    x: toFiniteNumber(tenant.invoiceCount),
    y: Number.parseFloat((toFiniteNumber(tenant.anomalyRate) * 100).toFixed(2)),
    z: Math.max(1, normalizeStatsSummary(tenantStatsById[tenant.id] || {}).invoicesCount),
    name: tenant.name,
    color: tenant.color,
  }));
  const stackedData = enrichedTenants.map((tenant) => {
    const typeCounts = {};
    (tenantStatsById[tenant.id]?.anomaliesByType ?? []).forEach((typeCount) => {
      typeCounts[normalizeAnomalyType(typeCount.type)] = toFiniteNumber(typeCount.count);
    });
    return {
      name: tenant.name.slice(0, 8),
      montant: typeCounts.montant || 0,
      doublon: typeCounts.doublon || 0,
      rythme: typeCounts.rythme || 0,
    };
  });

  return {
    activePipelineCount,
    allAlerts,
    allPipelines,
    allTenants: enrichedTenants,
    anomTypeData,
    clientAnomalyData,
    composedData,
    connData,
    criticalAlerts,
    enrichedTenants,
    invoiceVolumeData,
    overallAnomalyRate,
    pipelineStatusData,
    radarData,
    recentAlerts,
    scatterData,
    stackedData,
    storageModeDist,
    tenantStatsById,
    tenants,
    totalAnomalyCount,
    totalInvoiceAmount,
    totalInvoiceCount,
    unreadAlerts,
  };
}
