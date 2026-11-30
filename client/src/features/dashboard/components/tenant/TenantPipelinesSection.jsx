import { GitBranch } from "lucide-react";
import { Bar, BarChart, CartesianGrid, Cell, LabelList, Legend, PolarAngleAxis, PolarGrid, PolarRadiusAxis, Radar, RadarChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import { Badge } from "@/shared/ui/Badge";
import { CHART_COLORS, COLORS } from "@/constants/colors";
import { ChartSectionDivider } from "@/features/dashboard/components/tenant/TenantDashboardChrome";
import { formatDateTime, toFiniteNumber } from "@/utils/formatters";
import styles from "./TenantPipelinesSection.module.css";

export function TenantPipelinesSection({ pipelines, radarData, radarPipelines }) {
  const pipelineRows = pipelines.map((pipeline) => {
    const anomalyRate = toFiniteNumber(pipeline.anomalyRate);
    return {
      ...pipeline,
      name: pipeline.name || "Pipeline",
      connector: pipeline.connector || "Aucun",
      freq: pipeline.freq || "Manuel",
      invoicesProcessed: toFiniteNumber(pipeline.invoicesProcessed),
      kFactor: toFiniteNumber(pipeline.kFactor ?? pipeline.config?.kFactor ?? pipeline.config?.detection?.kFactor),
      tolerancePct: toFiniteNumber(pipeline.tolerancePct ?? pipeline.config?.tolerancePct ?? pipeline.config?.detection?.tolerancePct),
      anomalyRate,
      anomalyRatePct: Number.parseFloat((anomalyRate * 100).toFixed(2)),
      status: pipeline.status || "paused",
    };
  });

  return (
    <div className="fade-in">
      <ChartSectionDivider label="Vos pipelines" LucideComp={GitBranch} />

      <div className={styles.chartGrid}>
        <div className={`glass-card ${styles.card}`}>
          <div className={styles.sectionTitle}>Radar · santé des pipelines</div>
          {radarData.length > 0 ? (
            <ResponsiveContainer width="100%" height={260}>
              <RadarChart cx="50%" cy="50%" outerRadius={100} data={radarData}>
                <PolarGrid stroke={COLORS.grey200} />
                <PolarAngleAxis dataKey="metric" tick={{ fill: COLORS.grey600, fontSize: 11 }} />
                <PolarRadiusAxis angle={90} domain={[0, 100]} tick={{ fill: COLORS.grey400, fontSize: 8 }} />
                {radarPipelines.map((name, index) => <Radar key={name} name={name} dataKey={name} stroke={CHART_COLORS[index % CHART_COLORS.length]} fill={CHART_COLORS[index % CHART_COLORS.length]} fillOpacity={0.12} strokeWidth={2} />)}
                <Legend />
                <Tooltip formatter={(value) => [`${value}/100`]} />
              </RadarChart>
            </ResponsiveContainer>
          ) : (
            <div className={styles.emptyState}>Aucun pipeline</div>
          )}
        </div>

        <div className={`glass-card ${styles.card}`}>
          <div className={styles.sectionTitle}>Taux d'anomalies par pipeline</div>
          <ResponsiveContainer width="100%" height={260}>
            <BarChart data={pipelineRows.map((pipeline) => ({ name: pipeline.name.slice(0, 16), rate: pipeline.anomalyRatePct, inv: pipeline.invoicesProcessed }))} layout="vertical" margin={{ top: 4, right: 60, bottom: 4, left: 4 }}>
              <CartesianGrid strokeDasharray="3 3" stroke={COLORS.grey100} horizontal={false} />
              <XAxis type="number" tick={{ fontSize: 10, fill: COLORS.grey500 }} tickLine={false} axisLine={false} tickFormatter={(value) => `${value}%`} />
              <YAxis type="category" dataKey="name" tick={{ fontSize: 10, fill: COLORS.grey700 }} tickLine={false} axisLine={false} width={100} />
              <Tooltip formatter={(value) => [`${value}%`, "Taux"]} />
              <Bar dataKey="rate" name="Taux anomalies" radius={[0, 6, 6, 0]}>
                {pipelineRows.map((pipeline) => {
                  let cellFill = COLORS.success;
                  if (pipeline.anomalyRate > 0.02) cellFill = COLORS.red;
                  else if (pipeline.anomalyRate > 0.015) cellFill = COLORS.warning;
                  return <Cell key={pipeline.id} fill={cellFill} />;
                })}
                <LabelList dataKey="rate" position="right" formatter={(value) => `${value}%`} className={styles.rateLabel} />
              </Bar>
            </BarChart>
          </ResponsiveContainer>
        </div>
      </div>

      <div className={`glass-card ${styles.card}`}>
        <div className={styles.sectionTitle}>Détail des pipelines</div>
        <div className={styles.tableScroller}>
          <table className={styles.table}>
            <thead>
              <tr className={styles.headerRow}>
                {["Pipeline", "Connecteur", "Fréquence", "Factures", "K-Factor", "Tolérance", "Taux", "Statut", "Dernière exéc."].map((header) => <th key={header}>{header}</th>)}
              </tr>
            </thead>
            <tbody>
              {pipelineRows.map((pipeline) => {
                let statusBadgeType = "mute";
                if (pipeline.status === "actif") statusBadgeType = "ok";
                else if (pipeline.status === "warning") statusBadgeType = "warn";
                return (
                <tr key={pipeline.id} className={`table-row ${styles.dataRow}`}>
                  <td className={styles.pipelineName}>{pipeline.name}</td>
                  <td><Badge type="mute">{pipeline.connector}</Badge></td>
                  <td className={styles.frequency}>{pipeline.freq}</td>
                  <td className={styles.invoiceCount}>{pipeline.invoicesProcessed.toLocaleString("fr-FR")}</td>
                  <td className={styles.kFactor}>{pipeline.kFactor.toFixed(1)}</td>
                  <td className={styles.tolerance}>{pipeline.tolerancePct}%</td>
                  <td><span className={pipeline.anomalyRate > 0.02 ? styles.anomalyHigh : styles.anomalyOk}>{pipeline.anomalyRatePct}%</span></td>
                  <td><Badge type={statusBadgeType}>{pipeline.status}</Badge></td>
                  <td className={styles.lastRun}>{formatDateTime(pipeline.lastRun)}</td>
                </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
