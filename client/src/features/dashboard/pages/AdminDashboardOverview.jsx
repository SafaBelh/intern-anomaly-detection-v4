import { Bell, Building2, TrendingUp } from "lucide-react";
import { Area, Bar, BarChart, CartesianGrid, Cell, ComposedChart, LabelList, Legend, Line, Pie, PieChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import { COLORS, CHART_COLORS } from "@/constants/colors";
import { AdminSectionDivider } from "@/features/dashboard/components/admin/AdminDashboardChrome";
import { Badge } from "@/shared/ui/Badge";
import { CustomTip } from "@/shared/ui/CustomTip";
import { Icon } from "@/shared/ui/Icon";
import { formatCompactEuro, formatDateTime } from "@/utils/formatters";
import styles from "./AdminDashboardView.module.css";

const toneClassByColor = {
  [COLORS.red]: styles.toneRed,
  [COLORS.success]: styles.toneSuccess,
  [COLORS.warning]: styles.toneWarning,
  [COLORS.info]: styles.toneInfo,
  [COLORS.purple]: styles.tonePurple,
  [COLORS.teal]: styles.toneTeal,
  [COLORS.orange]: styles.toneOrange,
  [COLORS.pink]: styles.tonePink,
  [COLORS.redMid]: styles.toneRedMid,
};

const getToneClass = (color) => toneClassByColor[color] || styles.toneInfo;

export function AdminDashboardOverview({ dashboard }) {
  const {
    activePipelineCount,
    allPipelines,
    anomTypeData,
    composedData,
    connData,
    criticalAlerts,
    overallAnomalyRate,
    pipelineStatusData,
    recentAlerts,
    tenants,
    totalAnomalyCount,
    totalInvoiceAmount,
    totalInvoiceCount,
    unreadAlerts,
  } = dashboard;

  return (
    <div className="fade-in">
      <div className={styles.kpiGrid}>
        {[
          {
            label: "Locataires",
            val: tenants.length,
            sub: `${tenants.filter((tenant) => tenant.storage === "dedicated" || tenant.storage === "isolated").length} bases isolées`,
            color: COLORS.info,
            LucideComp: Building2,
          },
          {
            label: "Montant facturé",
            val: formatCompactEuro(totalInvoiceAmount),
            sub: "D'après factures backend",
            color: COLORS.success,
            icon: "chart",
          },
          {
            label: "Factures",
            val: totalInvoiceCount.toLocaleString("fr-FR"),
            sub: "Toutes entités",
            color: COLORS.info,
            icon: "fileText",
          },
          {
            label: "Anomalies",
            val: totalAnomalyCount.toLocaleString("fr-FR"),
            sub: `Taux ${overallAnomalyRate}%`,
            color: COLORS.red,
            icon: "triangle",
          },
          {
            label: "Pipelines",
            val: allPipelines.length,
            sub: `${activePipelineCount} actifs`,
            color: COLORS.success,
            icon: "pipelines",
          },
          {
            label: "Alertes",
            val: unreadAlerts,
            sub: `${criticalAlerts} critiques`,
            color: criticalAlerts > 0 ? COLORS.red : COLORS.warning,
            icon: "bell",
          },
          {
            label: "Taux global",
            val: `${overallAnomalyRate}%`,
            sub: "Anomalies / factures",
            color: COLORS.purple,
            icon: "bolt",
          },
        ].map((kpi, index) => {
          const KpiIcon = kpi.LucideComp;
          return (
            <div key={kpi.label} className={`kpi-card fade-up-${Math.min(3, index)} ${styles.kpiCard} ${getToneClass(kpi.color)}`}>
              <div className={styles.kpiIcon}>
                {KpiIcon ? <KpiIcon size={14} color={kpi.color} /> : <Icon name={kpi.icon} size={14} color={kpi.color} />}
              </div>
              <div className={styles.kpiValue}>{kpi.val}</div>
              <div className={styles.kpiLabel}>{kpi.label}</div>
              <div className={styles.kpiSub}>{kpi.sub}</div>
            </div>
          );
        })}
      </div>

      <AdminSectionDivider label="Tendances plateforme" lucide={TrendingUp} />

      <div className={styles.platformGrid}>
        <div className={`glass-card ${styles.chartCard}`}>
          <div className={styles.cardHeaderRow}>
            <div className={styles.cardTitle}>Volume + Taux d'anomalies · 12 mois</div>
            <Badge type="mute">Composé</Badge>
          </div>
          <div className={styles.legendChartWrap}>
            <ResponsiveContainer width="100%" height={230}>
              <ComposedChart data={composedData} margin={{ top: 4, right: 16, bottom: 4, left: 4 }}>
                <defs>
                  <linearGradient id="adgTotal" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="5%" stopColor={COLORS.info} stopOpacity={0.2} />
                    <stop offset="95%" stopColor={COLORS.info} stopOpacity={0} />
                  </linearGradient>
                  <linearGradient id="adgAnom" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="5%" stopColor={COLORS.red} stopOpacity={0.25} />
                    <stop offset="95%" stopColor={COLORS.red} stopOpacity={0} />
                  </linearGradient>
                </defs>
                <CartesianGrid strokeDasharray="3 3" stroke={COLORS.grey100} vertical={false} />
                <XAxis dataKey="m" tick={{ fontSize: 10, fill: COLORS.grey500 }} tickLine={false} axisLine={false} />
                <YAxis yAxisId="left" tick={{ fontSize: 10, fill: COLORS.grey500 }} tickLine={false} axisLine={false} />
                <YAxis yAxisId="right" orientation="right" tick={{ fontSize: 10, fill: COLORS.grey400 }} tickLine={false} axisLine={false} tickFormatter={(v) => `${v}%`} width={40} />
                <Tooltip content={<CustomTip />} />
                <Legend />
                <Area yAxisId="left" type="monotone" dataKey="total" name="Factures" stroke={COLORS.info} fill="url(#adgTotal)" strokeWidth={2} />
                <Area yAxisId="left" type="monotone" dataKey="anomalies" name="Anomalies" stroke={COLORS.red} fill="url(#adgAnom)" strokeWidth={2} />
                <Line yAxisId="right" type="monotone" dataKey="rate" name="Taux %" stroke={COLORS.warning} strokeWidth={2} dot={{ r: 3, fill: COLORS.warning }} strokeDasharray="4 2" />
              </ComposedChart>
            </ResponsiveContainer>
          </div>
        </div>

        <div className={`glass-card ${styles.chartCard} ${styles.pipelineCard}`}>
          <div className={styles.cardTitleWithMargin}>Statut des pipelines</div>
          <ResponsiveContainer width="100%" height={150}>
            <PieChart>
              <Pie data={pipelineStatusData} dataKey="count" nameKey="status" cx="50%" cy="50%" innerRadius={40} outerRadius={65} paddingAngle={4} startAngle={90} endAngle={450}>
                {pipelineStatusData.map((status) => (
                  <Cell key={status.status} fill={status.color} />
                ))}
                <LabelList dataKey="count" position="inside" fill="#fff" fontSize={11} fontWeight={700} />
              </Pie>
              <Tooltip formatter={(value, name) => [value, name]} />
            </PieChart>
          </ResponsiveContainer>
          <div className={styles.statusList}>
            {pipelineStatusData.map((status) => (
              <div key={status.status} className={`${styles.statusRow} ${getToneClass(status.color)}`}>
                <div className={styles.statusDot} />
                <div className={styles.statusName}>{status.status}</div>
                <div className={styles.statusCount}>{status.count}</div>
                <progress className={styles.statusProgress} max={Math.max(1, allPipelines.length)} value={status.count} />
              </div>
            ))}
          </div>
        </div>
      </div>

      <div className={styles.twoColumnGrid}>
        <div className={`glass-card ${styles.chartCard}`}>
          <div className={styles.cardTitleWithMargin}>Types d'anomalies · plateforme</div>
          <div className={styles.donutContentGrid}>
            <ResponsiveContainer width="100%" height={160}>
              <PieChart>
                <Pie data={anomTypeData} dataKey="count" cx="50%" cy="50%" innerRadius={45} outerRadius={70} paddingAngle={3}>
                  {anomTypeData.map((anomalyType) => (
                    <Cell key={anomalyType.type} fill={anomalyType.color} />
                  ))}
                </Pie>
                <Tooltip formatter={(value, name) => [value + " anomalies", name]} />
              </PieChart>
            </ResponsiveContainer>
            <div className={styles.anomalyList}>
              {anomTypeData.map((anomalyType) => (
                <div key={anomalyType.type} className={getToneClass(anomalyType.color)}>
                  <div className={styles.anomalyHeader}>
                    <div className={styles.anomalyNameWrap}>
                      <div className={styles.anomalyDot} />
                      <span className={styles.anomalyName}>{anomalyType.type}</span>
                    </div>
                    <span className={styles.anomalyCount}>{anomalyType.count}</span>
                  </div>
                  <progress className={styles.anomalyProgress} max={Math.max(1, totalAnomalyCount)} value={anomalyType.count} />
                </div>
              ))}
            </div>
          </div>
        </div>

        <div className={`glass-card ${styles.chartCard}`}>
          <div className={styles.cardTitleWithMargin}>Connecteurs utilisés</div>
          <ResponsiveContainer width="100%" height={160}>
            <BarChart data={connData} layout="vertical" margin={{ top: 4, right: 40, bottom: 4, left: 4 }}>
              <CartesianGrid strokeDasharray="3 3" stroke={COLORS.grey100} horizontal={false} />
              <XAxis type="number" tick={{ fontSize: 10, fill: COLORS.grey500 }} tickLine={false} axisLine={false} allowDecimals={false} />
              <YAxis type="category" dataKey="conn" tick={{ fontSize: 11, fill: COLORS.grey700, fontWeight: 600 }} tickLine={false} axisLine={false} width={50} />
              <Tooltip content={<CustomTip />} />
              <Bar dataKey="count" name="Pipelines" radius={[0, 6, 6, 0]}>
                {connData.map((connector, index) => (
                  <Cell key={connector.conn} fill={CHART_COLORS[index % CHART_COLORS.length]} />
                ))}
                <LabelList dataKey="count" position="right" fill={COLORS.grey500} fontSize={11} fontWeight={700} />
              </Bar>
            </BarChart>
          </ResponsiveContainer>
        </div>
      </div>

      <AdminSectionDivider label="Alertes récentes critiques" lucide={Bell} />
      <div className={styles.alertGrid}>
        {recentAlerts.slice(0, 4).map((alert) => (
          <div key={alert.id} className={`glass-card-sm ${styles.alertCard} ${alert.severity === "critical" ? styles.alertCritical : styles.alertWarning}`}>
            <div className={styles.alertDot} />
            <div className={styles.alertBody}>
              <div className={styles.alertMessage}>{alert.message}</div>
              <div className={styles.alertTimestamp}>{formatDateTime(alert.timestamp)}</div>
            </div>
            <span className={`badge badge-${alert.severity === "critical" ? "red" : "warn"} ${styles.alertBadge}`}>
              {alert.severity === "critical" ? "CRITIQUE" : "ALERTE"}
            </span>
          </div>
        ))}
      </div>
    </div>
  );
}
