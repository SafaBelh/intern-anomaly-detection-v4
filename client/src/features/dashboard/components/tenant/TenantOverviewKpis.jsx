import { Bell, FileText, GitBranch, ShieldAlert, TriangleAlert, Users } from "lucide-react";
import { COLORS } from "@/constants/colors";
import { formatCompactEuro, toFiniteNumber } from "@/utils/formatters";
import styles from "../../pages/TenantDashboardView.module.css";

export function TenantOverviewKpis({
  invoiceCount,
  totalAmount,
  anomalyCount,
  anomalyRate,
  anomalyAmount,
  activePipelines,
  pipelines,
  unreadAlertsCount,
  criticalAlertsCount,
  groupsCount,
  topGroupsByAnomaly,
  toneClass,
}) {
  return (
    <div className={styles.kpiGridSix}>
      {[
        {
          label: "Factures totales",
          val: toFiniteNumber(invoiceCount).toLocaleString("fr-FR"),
          sub: `${formatCompactEuro(Math.round(totalAmount))} total`,
          color: COLORS.info,
          LucideComp: FileText,
        },
        {
          label: "Anomalies",
          val: anomalyCount,
          sub: `Taux ${(toFiniteNumber(anomalyRate) * 100).toFixed(1)}%`,
          color: COLORS.red,
          LucideComp: TriangleAlert,
        },
        {
          label: "Montant suspect",
          val: formatCompactEuro(Math.round(anomalyAmount)),
          sub: `${((toFiniteNumber(anomalyAmount) / Math.max(1, toFiniteNumber(totalAmount))) * 100).toFixed(1)}% du total`,
          color: COLORS.warning,
          LucideComp: ShieldAlert,
        },
        {
          label: "Pipelines actifs",
          val: activePipelines.length,
          sub: `sur ${pipelines.length} total`,
          color: COLORS.success,
          LucideComp: GitBranch,
        },
        {
          label: "Alertes non-lues",
          val: unreadAlertsCount,
          sub: `${criticalAlertsCount} critiques`,
          color: criticalAlertsCount > 0 ? COLORS.red : COLORS.warning,
          LucideComp: Bell,
        },
        {
          label: "Groupes",
          val: groupsCount,
          sub: `${topGroupsByAnomaly.length} avec anomalies`,
          color: COLORS.purple,
          LucideComp: Users,
        },
      ].map((k, i) => (
        <div
          key={k.label}
          className={`kpi-card fade-up-${Math.min(3, i)} ${styles.kpiCard} ${toneClass(k.color)}`}
        >
          <div className={styles.kpiIconBox}>
            <k.LucideComp size={14} color={k.color} strokeWidth={2} />
          </div>
          <div className={styles.kpiValue}>{k.val}</div>
          <div className={styles.kpiLabel}>{k.label}</div>
          <div className={styles.kpiSub}>{k.sub}</div>
        </div>
      ))}
    </div>
  );
}
