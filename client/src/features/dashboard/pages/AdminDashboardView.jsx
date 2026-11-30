import { useState } from "react";
import { AdminAnomaliesSection } from "@/features/dashboard/components/admin/AdminAnomaliesSection";
import { AdminSectionNav } from "@/features/dashboard/components/admin/AdminDashboardChrome";
import { AdminPipelinesSection } from "@/features/dashboard/components/admin/AdminPipelinesSection";
import { AdminTenantsSection } from "@/features/dashboard/components/admin/AdminTenantsSection";
import { Icon } from "@/shared/ui/Icon";
import { PageHeader } from "@/shared/ui/PageHeader";
import { AdminDashboardOverview } from "./AdminDashboardOverview";
import styles from "./AdminDashboardView.module.css";
import { useAdminDashboardData } from "./useAdminDashboardData";

export function AdminDashboardView({ onNavigate }) {
  const [activeSection, setActiveSection] = useState("overview");
  const dashboard = useAdminDashboardData();
  const {
    activePipelineCount,
    allAlerts,
    allPipelines,
    allTenants,
    anomTypeData,
    clientAnomalyData,
    composedData,
    connData,
    criticalAlerts,
    enrichedTenants,
    invoiceVolumeData,
    overallAnomalyRate,
    radarData,
    scatterData,
    stackedData,
    storageModeDist,
    tenantStatsById,
    tenants,
    totalAnomalyCount,
    unreadAlerts,
  } = dashboard;

  return (
    <div className={styles.page}>
      <PageHeader
        eyebrow="Surveillance"
        title="Centre de contrôle"
        subtitle="Vue analytique globale · AnomalyIQ Admin"
        actions={(
          <>
            {criticalAlerts > 0 && (
              <div className={styles.criticalPill}>
                <span className={`pulse-dot ${styles.criticalDot}`} />
                <span className={styles.criticalText}>
                  {criticalAlerts} critique{criticalAlerts > 1 ? "s" : ""}
                </span>
              </div>
            )}
            <button onClick={() => onNavigate("alerts")} className={`btn-ghost ${styles.headerButton}`}>
              <Icon name="bell" size={13} /> {unreadAlerts} alertes
            </button>
            <button onClick={() => onNavigate("tenants")} className={`btn-primary ${styles.headerButton}`}>
              <Icon name="clients" size={13} color="#fff" /> Gérer locataires
            </button>
          </>
        )}
      />

      <AdminSectionNav activeSection={activeSection} setActiveSection={setActiveSection} />

      {activeSection === "overview" && <AdminDashboardOverview dashboard={dashboard} />}

      {activeSection === "tenants" && (
        <AdminTenantsSection
          tenants={tenants}
          enrichedTenants={enrichedTenants}
          allPipelines={allPipelines}
          tenantStatsById={tenantStatsById}
          invoiceVolumeData={invoiceVolumeData}
          storageModeDist={storageModeDist}
          radarData={radarData}
          stackedData={stackedData}
          scatterData={scatterData}
        />
      )}
      {activeSection === "pipelines" && (
        <AdminPipelinesSection
          allPipelines={allPipelines}
          activePipelineCount={activePipelineCount}
          connData={connData}
          allTenants={allTenants}
        />
      )}
      {activeSection === "anomalies" && (
        <AdminAnomaliesSection
          totalAnomalyCount={totalAnomalyCount}
          overallAnomalyRate={overallAnomalyRate}
          anomTypeData={anomTypeData}
          composedData={composedData}
          clientAnomalyData={clientAnomalyData}
          allAlerts={allAlerts}
          tenantStatsById={tenantStatsById}
          enrichedTenants={enrichedTenants}
        />
      )}
    </div>
  );
}
