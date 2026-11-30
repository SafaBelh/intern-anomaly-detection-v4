import { GitBranch, TrendingUp } from "lucide-react";
import { Area, Bar, BarChart, CartesianGrid, Cell, ComposedChart, Legend, Line, Pie, PieChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import { Badge } from "@/shared/ui/Badge";
import { CustomTip } from "@/shared/ui/CustomTip";
import { COLORS } from "@/constants/colors";
import { formatCompactEuro, formatDateTime, toFiniteNumber } from "@/utils/formatters";
import { ChartSectionDivider } from "@/features/dashboard/components/tenant/TenantDashboardChrome";
import styles from "@/features/dashboard/pages/TenantDashboardView.module.css";

export function TenantOverviewChartsSection({
  monthlyTrend,
  anomTypeData,
  composedData,
  sevData,
  alertsTotal,
  pipelines,
  onNavigate,
  toneClass,
  chartToneClass,
  pipelineStatusToneClass,
}) {
  let pipelineGridClass = styles.pipelineGridThree;
  if (pipelines.length <= 1) pipelineGridClass = styles.pipelineGridOne;
  else if (pipelines.length === 2) pipelineGridClass = styles.pipelineGridTwo;
  return (
    <>
      <ChartSectionDivider label="Tendances mensuelles" LucideComp={TrendingUp} />

      <div className={styles.gridTwoOne}>
        <div className={`glass-card ${styles.chartCard}`}>
          <div className={styles.chartHeaderRow}>
            <div className={styles.chartTitle}>Volume mensuel + taux d'anomalies</div>
            <Badge type="mute">12 mois</Badge>
          </div>
          <ResponsiveContainer width="100%" height={220}>
            <ComposedChart data={monthlyTrend} margin={{ top: 4, right: 16, bottom: 4, left: 4 }}>
              <defs>
                <linearGradient id="cliNorm" x1="0" y1="0" x2="0" y2="1">
                  <stop offset="5%" stopColor={COLORS.info} stopOpacity={0.22} />
                  <stop offset="95%" stopColor={COLORS.info} stopOpacity={0} />
                </linearGradient>
                <linearGradient id="cliAnom" x1="0" y1="0" x2="0" y2="1">
                  <stop offset="5%" stopColor={COLORS.red} stopOpacity={0.28} />
                  <stop offset="95%" stopColor={COLORS.red} stopOpacity={0} />
                </linearGradient>
              </defs>
              <CartesianGrid strokeDasharray="3 3" stroke={COLORS.grey100} vertical={false} />
              <XAxis dataKey="m" tick={{ fontSize: 10, fill: COLORS.grey500 }} tickLine={false} axisLine={false} />
              <YAxis yAxisId="left" tick={{ fontSize: 10, fill: COLORS.grey500 }} tickLine={false} axisLine={false} />
              <YAxis yAxisId="right" orientation="right" tickFormatter={(v) => `${v}%`} tick={{ fontSize: 10, fill: COLORS.grey400 }} tickLine={false} axisLine={false} width={36} />
              <Tooltip content={<CustomTip />} />
              <Legend />
              <Area yAxisId="left" type="monotone" dataKey="total" name="Total" stroke={COLORS.info} fill="url(#cliNorm)" strokeWidth={2} />
              <Area yAxisId="left" type="monotone" dataKey="anomalies" name="Anomalies" stroke={COLORS.red} fill="url(#cliAnom)" strokeWidth={2} />
              <Line yAxisId="right" type="monotone" dataKey="rate" name="Taux %" stroke={COLORS.warning} strokeWidth={2} dot={{ r: 3, fill: COLORS.warning }} strokeDasharray="4 2" />
            </ComposedChart>
          </ResponsiveContainer>
        </div>

        <div className={`glass-card ${styles.chartCard}`}>
          <div className={styles.chartTitleSpaced}>Types d'anomalies</div>
          {anomTypeData.length > 0 ? (
            <>
              <ResponsiveContainer width="100%" height={140}>
                <PieChart>
                  <Pie data={anomTypeData} dataKey="count" cx="50%" cy="50%" innerRadius={38} outerRadius={60} paddingAngle={3}>
                    {anomTypeData.map((d) => <Cell key={d.type} fill={d.color} />)}
                  </Pie>
                  <Tooltip formatter={(v, n) => [v + " anomalies", n]} />
                </PieChart>
              </ResponsiveContainer>
              <div className={styles.legendListTight}>
                {anomTypeData.map((d, index) => (
                  <div key={d.type}>
                    <div className={styles.legendRowSpace}>
                      <div className={styles.legendItemLabel}>
                        <div className={`${styles.legendDotSmall} ${chartToneClass(index)}`} />
                        <span className={styles.legendName}>{d.type}</span>
                      </div>
                      <span className={`${styles.legendValue} ${chartToneClass(index)}`}>{d.count} · {(toFiniteNumber(d.pct) * 100).toFixed(0)}%</span>
                    </div>
                    <progress className={`${styles.progressLine} ${chartToneClass(index)}`} value={d.pct} max="1" />
                  </div>
                ))}
              </div>
            </>
          ) : (
            <div className={styles.emptyState}>Aucune anomalie détectée</div>
          )}
        </div>
      </div>

      <div className={styles.gridTwoEqual}>
        <div className={`glass-card ${styles.chartCard}`}>
          <div className={styles.chartTitleSpaced}>Montants normaux vs suspects · mensuel</div>
          <ResponsiveContainer width="100%" height={200}>
            <BarChart data={composedData} margin={{ top: 4, right: 8, bottom: 4, left: 4 }}>
              <CartesianGrid strokeDasharray="3 3" stroke={COLORS.grey100} vertical={false} />
              <XAxis dataKey="m" tick={{ fontSize: 10, fill: COLORS.grey500 }} tickLine={false} axisLine={false} />
              <YAxis tickFormatter={formatCompactEuro} tick={{ fontSize: 10, fill: COLORS.grey500 }} tickLine={false} axisLine={false} />
              <Tooltip content={<CustomTip />} />
              <Legend />
              <Bar dataKey="normalAmt" name="Normal €" stackId="a" fill={COLORS.info} radius={[0, 0, 0, 0]} />
              <Bar dataKey="anomalyAmt" name="Suspect €" stackId="a" fill={COLORS.red} radius={[4, 4, 0, 0]} />
            </BarChart>
          </ResponsiveContainer>
        </div>

        <div className={`glass-card ${styles.chartCard}`}>
          <div className={styles.chartTitleSpaced}>Sévérité des alertes</div>
          {sevData.length > 0 ? (
            <div className={styles.donutWithLegend}>
              <PieChart width={140} height={140}>
                <Pie data={sevData} dataKey="c" nameKey="s" cx="50%" cy="50%" innerRadius={35} outerRadius={60} paddingAngle={3} startAngle={90} endAngle={450}>
                  {sevData.map((d) => <Cell key={d.s} fill={d.color} />)}
                </Pie>
                <Tooltip formatter={(v, n) => [v + " alertes", n]} />
              </PieChart>
              <div className={styles.legendColumn}>
                {sevData.map((d) => (
                  <div key={d.s}>
                    <div className={styles.legendRowSpace}>
                      <div className={styles.legendItemLabel}>
                        <div className={`${styles.legendDot} ${toneClass(d.color)}`} />
                        <span className={styles.legendName}>{d.s}</span>
                      </div>
                      <span className={`${styles.legendValueLarge} ${toneClass(d.color)}`}>{d.c}</span>
                    </div>
                    <progress className={`${styles.progressLine} ${toneClass(d.color)}`} value={d.c} max={Math.max(1, alertsTotal)} />
                  </div>
                ))}
              </div>
            </div>
          ) : (
            <div className={styles.emptyState}>Aucune alerte</div>
          )}
        </div>
      </div>

      <ChartSectionDivider label="Vos pipelines" LucideComp={GitBranch} />
      <div className={pipelineGridClass}>
        {pipelines.map((p) => {
          let iconColor = COLORS.grey400;
          let statusBadgeType = "mute";
          if (p.status === "actif") { iconColor = COLORS.success; statusBadgeType = "ok"; }
          else if (p.status === "warning") { iconColor = COLORS.warning; statusBadgeType = "warn"; }
          return (
          <button key={p.id} onClick={() => onNavigate("pipelines")} className={`glass-card card-hover ${styles.pipelineCard}`}>
            <div className={styles.pipelineHeader}>
              <div className={styles.pipelineTitleRow}>
                <div className={`${styles.pipelineIconBox} ${pipelineStatusToneClass(p.status)}`}>
                  <GitBranch size={14} color={iconColor} strokeWidth={2} />
                </div>
                <span className={styles.pipelineName}>{p.name}</span>
              </div>
              <Badge type={statusBadgeType}>{p.status}</Badge>
            </div>
            <div className={styles.pipelineMetricGrid}>
              {[
                { label: "Factures", val: toFiniteNumber(p.invoicesProcessed).toLocaleString("fr-FR"), color: COLORS.info },
                { label: "Taux anomalies", val: `${(toFiniteNumber(p.anomalyRate) * 100).toFixed(2)}%`, color: toFiniteNumber(p.anomalyRate) > 0.02 ? COLORS.red : COLORS.success },
                { label: "Connecteur", val: p.connector || "Aucun", color: COLORS.grey600 },
                { label: "Fréquence", val: p.freq || "Manuel", color: COLORS.grey600 },
              ].map((item) => (
                <div key={item.label}>
                  <div className={styles.pipelineMetricLabel}>{item.label}</div>
                  <div className={`${styles.pipelineMetricValue} ${toneClass(item.color)}`}>{item.val}</div>
                </div>
              ))}
            </div>
            {p.lastRun && <div className={styles.pipelineLastRun}>Dernière exéc. {formatDateTime(p.lastRun)}</div>}
          </button>
          );
        })}
      </div>
    </>
  );
}
