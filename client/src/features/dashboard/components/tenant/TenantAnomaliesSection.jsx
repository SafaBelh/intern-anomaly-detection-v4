import { TriangleAlert } from "lucide-react";
import { Area, AreaChart, Bar, BarChart, CartesianGrid, Cell, LabelList, Legend, Pie, PieChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import { Badge } from "@/shared/ui/Badge";
import { CustomTip } from "@/shared/ui/CustomTip";
import { COLORS, CHART_COLORS } from "@/constants/colors";
import { formatAnomalyScore, formatCompactEuro, formatDateTime, formatEuro, normalizeAnomalyType, toFiniteNumber } from "@/utils/formatters";
import { ChartSectionDivider } from "@/features/dashboard/components/tenant/TenantDashboardChrome";
import styles from "@/features/dashboard/pages/TenantDashboardView.module.css";

export function TenantAnomaliesSection({
  anomalyCount,
  anomalyRate,
  anomalyAmount,
  topGroupsByAnomaly,
  monthlyTrend,
  anomTypeData,
  groupData,
  recentAnomalies,
  toneClass,
  chartToneClass,
  anomalyScoreToneClass,
}) {
  return (
    <div className="fade-in">
      <ChartSectionDivider label="Détail des anomalies" LucideComp={TriangleAlert} />

      <div className={styles.kpiGridFour}>
        {[
          { label: "Total anomalies", val: anomalyCount, color: COLORS.red },
          { label: "Taux global", val: `${(toFiniteNumber(anomalyRate) * 100).toFixed(2)}%`, color: COLORS.warning },
          { label: "Montant suspect", val: formatCompactEuro(Math.round(anomalyAmount)), color: COLORS.red },
          { label: "Groupes touchés", val: topGroupsByAnomaly.length, color: COLORS.purple },
        ].map((k) => (
          <div key={k.label} className={`glass-card-sm ${styles.miniKpiCard} ${toneClass(k.color)}`}>
            <div className={styles.miniKpiValue}>{k.val}</div>
            <div className={styles.miniKpiLabel}>{k.label}</div>
          </div>
        ))}
      </div>

      <div className={styles.gridTwoOne}>
        <div className={`glass-card ${styles.chartCard}`}>
          <div className={styles.chartTitleSpaced}>Évolution anomalies · 12 mois</div>
          <ResponsiveContainer width="100%" height={220}>
            <AreaChart data={monthlyTrend} margin={{ top: 4, right: 8, bottom: 4, left: 4 }}>
              <defs>
                <linearGradient id="cliAnomEv" x1="0" y1="0" x2="0" y2="1">
                  <stop offset="5%" stopColor={COLORS.red} stopOpacity={0.3} />
                  <stop offset="95%" stopColor={COLORS.red} stopOpacity={0} />
                </linearGradient>
                <linearGradient id="cliRateEv" x1="0" y1="0" x2="0" y2="1">
                  <stop offset="5%" stopColor={COLORS.warning} stopOpacity={0.2} />
                  <stop offset="95%" stopColor={COLORS.warning} stopOpacity={0} />
                </linearGradient>
              </defs>
              <CartesianGrid strokeDasharray="3 3" stroke={COLORS.grey100} vertical={false} />
              <XAxis dataKey="m" tick={{ fontSize: 10, fill: COLORS.grey500 }} tickLine={false} axisLine={false} />
              <YAxis yAxisId="left" tick={{ fontSize: 10, fill: COLORS.grey500 }} tickLine={false} axisLine={false} />
              <YAxis yAxisId="right" orientation="right" tickFormatter={(v) => `${v}%`} tick={{ fontSize: 10, fill: COLORS.grey400 }} tickLine={false} axisLine={false} width={36} />
              <Tooltip content={<CustomTip />} />
              <Legend />
              <Area yAxisId="left" type="monotone" dataKey="anomalies" name="Anomalies" stroke={COLORS.red} fill="url(#cliAnomEv)" strokeWidth={2.5} />
              <Area yAxisId="right" type="monotone" dataKey="rate" name="Taux %" stroke={COLORS.warning} fill="url(#cliRateEv)" strokeWidth={2} strokeDasharray="5 3" />
            </AreaChart>
          </ResponsiveContainer>
        </div>

        <div className={`glass-card ${styles.chartCard}`}>
          <div className={styles.chartTitleSpaced}>Répartition par type</div>
          {anomTypeData.length > 0 ? (
            <>
              <ResponsiveContainer width="100%" height={150}>
                <PieChart>
                  <Pie data={anomTypeData} dataKey="count" cx="50%" cy="50%" innerRadius={40} outerRadius={65} paddingAngle={4} startAngle={90} endAngle={450}>
                    {anomTypeData.map((d) => <Cell key={d.type} fill={d.color} />)}
                    <LabelList dataKey="count" position="inside" fill="#fff" fontSize={11} fontWeight={700} />
                  </Pie>
                  <Tooltip formatter={(v, n) => [v + " anomalies", n]} />
                </PieChart>
              </ResponsiveContainer>
              <div className={styles.legendList}>
                {anomTypeData.map((d, index) => (
                  <div key={d.type} className={styles.legendRow}>
                    <div className={`${styles.legendDotSmall} ${chartToneClass(index)}`} />
                    <span className={styles.legendNameFlex}>{d.type}</span>
                    <span className={`${styles.legendValue} ${chartToneClass(index)}`}>{d.count}</span>
                    <span className={styles.legendPct}>{(toFiniteNumber(d.pct) * 100).toFixed(0)}%</span>
                  </div>
                ))}
              </div>
            </>
          ) : (
            <div className={styles.emptyState}>Aucune anomalie</div>
          )}
        </div>
      </div>

      <div className={styles.gridTwoEqual}>
        <div className={`glass-card ${styles.chartCard}`}>
          <div className={styles.chartTitleSpaced}>Groupes avec le plus d'anomalies</div>
          <ResponsiveContainer width="100%" height={200}>
            <BarChart data={topGroupsByAnomaly} layout="vertical" margin={{ top: 4, right: 50, bottom: 4, left: 4 }}>
              <CartesianGrid strokeDasharray="3 3" stroke={COLORS.grey100} horizontal={false} />
              <XAxis type="number" tick={{ fontSize: 10, fill: COLORS.grey500 }} tickLine={false} axisLine={false} />
              <YAxis type="category" dataKey="name" tick={{ fontSize: 10, fill: COLORS.grey700 }} tickLine={false} axisLine={false} width={70} />
              <Tooltip />
              <Bar dataKey="anomalies" name="Anomalies" radius={[0, 6, 6, 0]}>
                {topGroupsByAnomaly.map((g, i) => <Cell key={g.name} fill={CHART_COLORS[i % CHART_COLORS.length]} />)}
                <LabelList dataKey="anomalies" position="right" fill={COLORS.grey500} fontSize={10} />
              </Bar>
            </BarChart>
          </ResponsiveContainer>
        </div>

        <div className={`glass-card ${styles.chartCard}`}>
          <div className={styles.chartTitleSpaced}>Taux d'anomalies par groupe</div>
          <ResponsiveContainer width="100%" height={200}>
            <BarChart data={groupData.slice(0, 6)} margin={{ top: 4, right: 8, bottom: 20, left: 4 }}>
              <CartesianGrid strokeDasharray="3 3" stroke={COLORS.grey100} vertical={false} />
              <XAxis dataKey="name" tick={{ fontSize: 9, fill: COLORS.grey700, angle: -20, textAnchor: "end" }} tickLine={false} axisLine={false} interval={0} />
              <YAxis tickFormatter={(v) => `${v}%`} tick={{ fontSize: 10, fill: COLORS.grey500 }} tickLine={false} axisLine={false} />
              <Tooltip formatter={(v) => [`${v}%`, "Taux"]} />
              <Bar dataKey="rate" name="Taux %" radius={[6, 6, 0, 0]}>
                {groupData.slice(0, 6).map((s) => {
                  let cellFill = COLORS.success;
                  if (s.rate > 2) cellFill = COLORS.red;
                  else if (s.rate > 1) cellFill = COLORS.warning;
                  return <Cell key={s.name} fill={cellFill} />;
                })}
                <LabelList dataKey="rate" position="top" formatter={(v) => `${v}%`} fill={COLORS.grey500} fontSize={10} />
              </Bar>
            </BarChart>
          </ResponsiveContainer>
        </div>
      </div>

      <div className={`glass-card ${styles.chartCard}`}>
        <div className={styles.chartTitleSpaced}>Dernières factures anomalies</div>
        <div className={styles.tableScroll}>
          <table className={styles.anomalyTable}>
            <thead>
              <tr className={styles.tableHeadRow}>
                {["Référence", "Groupe", "Montant", "Type anomalie", "Score", "Statut", "Date"].map((header) => (
                  <th key={header} className={styles.tableHeadCell}>{header}</th>
                ))}
              </tr>
            </thead>
            <tbody>
              {recentAnomalies.map((invoice) => {
                const anomalyTypeNorm = normalizeAnomalyType(invoice.anomalyType);
                let anomalyBadgeTone = "info";
                if (anomalyTypeNorm === "montant") anomalyBadgeTone = "red";
                else if (anomalyTypeNorm === "doublon") anomalyBadgeTone = "warn";
                return (
                <tr key={invoice.id} className={`table-row ${styles.tableRow}`}>
                  <td className={styles.referenceCell}>{invoice.reference}</td>
                  <td className={styles.supplierCell}>{invoice.groupName || invoice.groupLabel || invoice.groupKey || "—"}</td>
                  <td className={styles.amountCell}>{formatEuro(Math.round(toFiniteNumber(invoice.amount)))}</td>
                  <td className={styles.tableCell}>
                    <span className={`badge badge-${anomalyBadgeTone} ${styles.anomalyTypeBadge}`}>
                      {anomalyTypeNorm}
                    </span>
                  </td>
                  <td className={styles.tableCell}>
                    <span className={`${styles.scoreText} ${anomalyScoreToneClass(invoice.anomalyScore)}`}>
                      {formatAnomalyScore(invoice.anomalyScore)}
                    </span>
                  </td>
                  <td className={styles.tableCell}><Badge type="red">Anomalie</Badge></td>
                  <td className={styles.dateCell}>{formatDateTime(invoice.date, { dateStyle: "short" })}</td>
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
