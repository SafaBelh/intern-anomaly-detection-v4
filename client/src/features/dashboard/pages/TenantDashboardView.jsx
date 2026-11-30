import { useEffect, useMemo, useState } from "react";
import { GitBranch, TriangleAlert } from "lucide-react";
import { PageHeader } from "@/shared/ui/PageHeader";
import { COLORS } from "@/constants/colors";
import { useSession } from "@/features/auth/model/useSession";
import { selectAlertsForTenant } from "@/features/alerts/model/alertSelectors";
import { selectPipelinesForTenant } from "@/features/pipelines/model/pipelineSelectors";
import { selectTenants } from "@/features/tenants/model/tenantSelectors";
import { useAppSelector } from "@/store/hooks";
import { loadAlertsForTenant, loadPipelinesForTenant } from "@/shared/model/dataLoaders";
import { formatGroupLabel, normalizeAnomalyType, toFiniteNumber } from "@/utils/formatters";
import { getTenantStatsCharts, getTenantStatsSummary } from "@/features/dashboard/api/DashboardApi";
import { getDocuments } from "@/features/documents/api/documentsApi";
import { TenantSectionNav } from "@/features/dashboard/components/tenant/TenantDashboardChrome";
import { buildTenantDashboardData } from "@/features/dashboard/model/tenantDashboardModel";
import { logError } from "@/shared/utils/logError";
import { TenantAlertsSection } from "@/features/dashboard/components/tenant/TenantAlertsSection";
import { TenantAnomaliesSection } from "@/features/dashboard/components/tenant/TenantAnomaliesSection";
import { TenantFacturesSection } from "@/features/dashboard/components/tenant/TenantFacturesSection";
import { TenantOverviewChartsSection } from "@/features/dashboard/components/tenant/TenantOverviewChartsSection";
import { TenantOverviewKpis } from "@/features/dashboard/components/tenant/TenantOverviewKpis";
import { TenantPipelinesSection } from "@/features/dashboard/components/tenant/TenantPipelinesSection";
import styles from "./TenantDashboardView.module.css";

const toneClassByColor = {
  [COLORS.red]: styles.toneRed,
  [COLORS.warning]: styles.toneWarning,
  [COLORS.info]: styles.toneInfo,
  [COLORS.success]: styles.toneSuccess,
  [COLORS.purple]: styles.tonePurple,
  [COLORS.teal]: styles.toneTeal,
  [COLORS.orange]: styles.toneOrange,
  [COLORS.pink]: styles.tonePink,
  [COLORS.redMid]: styles.toneRedMid,
  [COLORS.grey400]: styles.toneGrey400,
  [COLORS.grey600]: styles.toneGrey600,
};
const chartToneClassByIndex = [styles.toneRed, styles.toneWarning, styles.toneInfo, styles.tonePurple];
const toneClass = (color) => toneClassByColor[color] || styles.toneInfo;
const chartToneClass = (index) => chartToneClassByIndex[index % chartToneClassByIndex.length];
const pipelineStatusToneClass = (status) => {
  if (status === "actif") return styles.toneSuccess;
  if (status === "warning") return styles.toneWarning;
  return styles.toneGrey400;
};
const planLabel = (plan) => {
  const key = String(plan || "").toUpperCase();
  if (key === "TENANT" || key === "USER") return "Locataire";
  if (key === "ADMIN" || key === "ENGINE_ADMIN") return "Administration";
  return plan || "Compte";
};
const anomalyScoreToneClass = (score) => {
  const value = toFiniteNumber(score, 0);
  const ratio = value > 1 ? value / 100 : value;
  if (ratio > 0.85) return styles.toneRed;
  if (ratio > 0.7) return styles.toneWarning;
  return styles.toneSuccess;
};

export function TenantDashboardView({ onNavigate }) {
  const { tenant } = useSession();
  const [activeSection, setActiveSection] = useState("overview");
  const [stats, setStats] = useState(null);
  const [charts, setCharts] = useState(null);
  const [recentAnomalies, setRecentAnomalies] = useState([]);
  const tenantId = tenant?.id;
  const pipelines = useAppSelector((state) => selectPipelinesForTenant(state, tenantId));
  const tenantAlerts = useAppSelector((state) => selectAlertsForTenant(state, tenantId));
  const allTenants = useAppSelector(selectTenants);
  const subAccounts = useMemo(() => allTenants.filter((item) => item.parentId === tenantId), [allTenants, tenantId]);

  useEffect(() => {
    if (!tenantId) return;
    loadPipelinesForTenant(tenantId).catch((error) => logError("loadPipelinesForTenant", error));
    loadAlertsForTenant(tenantId).catch((error) => logError("loadAlertsForTenant", error));
    getTenantStatsSummary({ adminTenantId: tenantId }).then(setStats).catch(() => setStats(null));
    getTenantStatsCharts({ adminTenantId: tenantId }).then(setCharts).catch(() => setCharts(null));
    getDocuments({ status: "ANOMALY", recordType: "INVOICE", size: 10, adminTenantId: tenantId })
      .then(res => setRecentAnomalies((res?.content || res || []).map((document) => ({
        ...document,
        reference: document.reference || document.sourceKey || document.id,
        groupName: formatGroupLabel(document.groupLabel || document.groupKey),
        anomalyType: normalizeAnomalyType(document.anomalyType),
        anomalyScore: document.anomalyScore ?? document.score,
        date: document.date || document.documentDate || document.invoiceDate,
      }))))
      .catch(() => setRecentAnomalies([]));
  }, [tenantId]);

  const monthlyTrend = useMemo(
    () => (stats?.monthlyTrend ?? []).map((bucket) => {
      const total = toFiniteNumber(bucket.total);
      const anomalies = toFiniteNumber(bucket.anomalies);
      const amount = toFiniteNumber(bucket.amount);
      const anomalyAmount = toFiniteNumber(bucket.anomalyAmount);
      return {
        m: String(bucket.month || "").slice(5) || String(bucket.month || "—"),
        total,
        anomalies,
        normal: Math.max(0, total - anomalies),
        amount,
        anomalyAmount,
        rate: total ? Number.parseFloat(((anomalies / total) * 100).toFixed(2)) : 0,
      };
    }),
    [stats]
  );

  if (!tenant) return null;

  const {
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
  } = buildTenantDashboardData({ stats, charts, pipelines, monthlyTrend, tenantAlerts });

  return (
    <div className={styles.page}>
      <PageHeader
        eyebrow="Surveillance"
        title={tenant.name}
        subtitle={`${planLabel(tenant.plan)} · ${subAccounts.length} partenaire ERP${subAccounts.length > 1 ? "s" : ""} · ${activePipelines.length}/${pipelines.length} pipelines actifs`}
        actions={(
          <>
            {criticalAlertsCount > 0 && (
              <div className={styles.criticalPill}>
                <span className={`pulse-dot ${styles.criticalDot}`} />
                <span className={styles.criticalText}>{criticalAlertsCount} critique{criticalAlertsCount > 1 ? "s" : ""}</span>
              </div>
            )}
            <button onClick={() => onNavigate("anomalies")} className={`btn-ghost ${styles.headerButton}`}>
              <TriangleAlert size={13} /> {anomalyCount} anomalies
            </button>
            <button onClick={() => onNavigate("pipelines")} className={`btn-primary ${styles.headerButton}`}>
              <GitBranch size={13} color="#fff" /> Pipelines
            </button>
          </>
        )}
      />

      <TenantSectionNav activeSection={activeSection} setActiveSection={setActiveSection} />

      {activeSection === "overview" && (
        <div className="fade-in">
          <TenantOverviewKpis
            invoiceCount={invoiceCount}
            totalAmount={totalAmount}
            anomalyCount={anomalyCount}
            anomalyRate={anomalyRate}
            anomalyAmount={anomalyAmount}
            activePipelines={activePipelines}
            pipelines={pipelines}
            unreadAlertsCount={unreadAlertsCount}
            criticalAlertsCount={criticalAlertsCount}
            groupsCount={groupsCount}
            topGroupsByAnomaly={topGroupsByAnomaly}
            toneClass={toneClass}
          />
          <TenantOverviewChartsSection
            monthlyTrend={monthlyTrend}
            anomTypeData={anomTypeData}
            composedData={composedData}
            sevData={sevData}
            alertsTotal={alertsTotal}
            pipelines={pipelines}
            onNavigate={onNavigate}
            toneClass={toneClass}
            chartToneClass={chartToneClass}
            pipelineStatusToneClass={pipelineStatusToneClass}
          />
        </div>
      )}

      {activeSection === "factures" && (
        <TenantFacturesSection
          invoiceCount={invoiceCount}
          totalAmount={totalAmount}
          groupsCount={groupsCount}
          buckets={buckets}
          groupData={groupData}
          normalScatter={normalScatter}
          anomalyScatter={anomalyScatter}
          toneClass={toneClass}
        />
      )}

      {activeSection === "anomalies" && (
        <TenantAnomaliesSection
          anomalyCount={anomalyCount}
          anomalyRate={anomalyRate}
          anomalyAmount={anomalyAmount}
          topGroupsByAnomaly={topGroupsByAnomaly}
          monthlyTrend={monthlyTrend}
          anomTypeData={anomTypeData}
          groupData={groupData}
          recentAnomalies={recentAnomalies}
          toneClass={toneClass}
          chartToneClass={chartToneClass}
          anomalyScoreToneClass={anomalyScoreToneClass}
        />
      )}

      {activeSection === "pipelines" && (
        <TenantPipelinesSection pipelines={pipelines} radarData={radarData} radarPipelines={radarPipelines} />
      )}

      {activeSection === "alertes" && (
        <TenantAlertsSection
          alertsTotal={alertsTotal}
          unreadAlertsCount={unreadAlertsCount}
          criticalAlertsCount={criticalAlertsCount}
          treatedAlertsCount={treatedAlertsCount}
          alertTypeData={alertTypeData}
          sevData={sevData}
          tenantAlerts={tenantAlerts}
        />
      )}
    </div>
  );
}
