import { FileText, TriangleAlert } from "lucide-react";
import { Bar, BarChart, CartesianGrid, Cell, LabelList, Legend, PolarAngleAxis, PolarGrid, PolarRadiusAxis, Radar, RadarChart, ResponsiveContainer, Scatter, ScatterChart, Tooltip, XAxis, YAxis } from "recharts";
import { COLORS, CHART_COLORS } from "@/constants/colors";
import { formatCompactEuro, formatEuro, toFiniteNumber } from "@/utils/formatters";
import { ChartSectionDivider } from "@/features/dashboard/components/tenant/TenantDashboardChrome";
import styles from "@/features/dashboard/pages/TenantDashboardView.module.css";

function FactureScatterTooltip({ active, payload }) {
  if (!active || !payload?.length) return null;
  const data = payload[0]?.payload;
  return (
    <div className={styles.scatterTooltip}>
      <div className={styles.scatterTooltipTitle}>{data?.name}</div>
      <div className={styles.infoText}>Montant: {formatEuro(data?.y)}</div>
      {data?.isAnomaly && (
        <div className={styles.dangerText}>
          <TriangleAlert size={11} color={COLORS.red} /> Anomalie détectée
        </div>
      )}
    </div>
  );
}

export function TenantFacturesSection({
  invoiceCount,
  totalAmount,
  groupsCount,
  buckets,
  groupData,
  normalScatter,
  anomalyScatter,
  toneClass,
}) {
  return (
    <div className="fade-in">
      <ChartSectionDivider label="Analyse des factures" LucideComp={FileText} />

      <div className={styles.kpiGridFour}>
        {[
          { label: "Total factures", val: toFiniteNumber(invoiceCount).toLocaleString("fr-FR"), color: COLORS.info },
          { label: "Montant total", val: formatCompactEuro(Math.round(totalAmount)), color: COLORS.success },
          { label: "Montant moyen", val: formatCompactEuro(Math.round(toFiniteNumber(totalAmount) / Math.max(1, toFiniteNumber(invoiceCount)))), color: COLORS.teal },
          { label: "Groupes", val: groupsCount, color: COLORS.purple },
        ].map((k) => (
          <div key={k.label} className={`glass-card-sm ${styles.miniKpiCard} ${toneClass(k.color)}`}>
            <div className={styles.miniKpiValue}>{k.val}</div>
            <div className={styles.miniKpiLabel}>{k.label}</div>
          </div>
        ))}
      </div>

      <div className={styles.gridTwoEqual}>
        <div className={`glass-card ${styles.chartCard}`}>
          <div className={styles.chartTitleSpaced}>Distribution des montants</div>
          <ResponsiveContainer width="100%" height={200}>
            <BarChart data={buckets.map(({ range, count }) => ({ range, count: toFiniteNumber(count) }))} margin={{ top: 4, right: 8, bottom: 4, left: 4 }}>
              <CartesianGrid strokeDasharray="3 3" stroke={COLORS.grey100} vertical={false} />
              <XAxis dataKey="range" tick={{ fontSize: 10, fill: COLORS.grey700 }} tickLine={false} axisLine={false} />
              <YAxis tick={{ fontSize: 10, fill: COLORS.grey500 }} tickLine={false} axisLine={false} />
              <Tooltip />
              <Bar dataKey="count" name="Factures" radius={[8, 8, 0, 0]}>
                {buckets.map((b, i) => <Cell key={b.range} fill={CHART_COLORS[i % CHART_COLORS.length]} />)}
                <LabelList dataKey="count" position="top" fill={COLORS.grey500} fontSize={10} fontWeight={700} />
              </Bar>
            </BarChart>
          </ResponsiveContainer>
        </div>

        <div className={`glass-card ${styles.chartCard}`}>
          <div className={styles.chartTitleSpaced}>Volume par groupe</div>
          <ResponsiveContainer width="100%" height={230}>
            <BarChart data={groupData.slice(0, 6)} layout="vertical" margin={{ top: 4, right: 72, bottom: 4, left: 12 }}>
              <CartesianGrid strokeDasharray="3 3" stroke={COLORS.grey100} horizontal={false} />
              <XAxis type="number" tick={{ fontSize: 10, fill: COLORS.grey500 }} tickLine={false} axisLine={false} />
              <YAxis type="category" dataKey="name" tick={{ fontSize: 10, fill: COLORS.grey700 }} tickLine={false} axisLine={false} width={120} />
              <Tooltip />
              <Bar dataKey="total" name="Factures" radius={[0, 6, 6, 0]}>
                {groupData.slice(0, 6).map((g, i) => <Cell key={g.name} fill={CHART_COLORS[i % CHART_COLORS.length]} />)}
                <LabelList dataKey="total" position="right" fill={COLORS.grey500} fontSize={10} />
              </Bar>
            </BarChart>
          </ResponsiveContainer>
        </div>
      </div>

      <div className={`glass-card ${styles.chartCard} ${styles.spacedCard}`}>
        <div className={styles.chartTitleSpaced}>Nuage de points — montants factures (rouge = anomalie)</div>
        <ResponsiveContainer width="100%" height={220}>
          <ScatterChart margin={{ top: 8, right: 16, bottom: 8, left: 8 }}>
            <CartesianGrid strokeDasharray="3 3" stroke={COLORS.grey100} />
            <XAxis type="number" dataKey="x" name="Index" tick={{ fontSize: 10, fill: COLORS.grey500 }} tickLine={false} label={{ value: "Index", position: "insideBottom", offset: -2, fill: COLORS.grey400, fontSize: 10 }} />
            <YAxis type="number" dataKey="y" name="Montant €" tickFormatter={formatCompactEuro} tick={{ fontSize: 10, fill: COLORS.grey500 }} tickLine={false} axisLine={false} label={{ value: "Montant €", angle: -90, position: "insideLeft", fill: COLORS.grey400, fontSize: 10 }} />
            <Tooltip
              content={<FactureScatterTooltip />}
            />
            <Scatter name="Normal" data={normalScatter} fill={COLORS.info} fillOpacity={0.5} r={3} />
            <Scatter name="Anomalie" data={anomalyScatter} fill={COLORS.red} fillOpacity={0.85} r={5} />
            <Legend />
          </ScatterChart>
        </ResponsiveContainer>
      </div>

      <div className={`glass-card ${styles.chartCard}`}>
        <div className={styles.chartTitleSpaced}>Radar · profil groupes (top 5)</div>
        {(() => {
          const top5 = groupData.slice(0, 5);
          const maxAmt = Math.max(...top5.map((s) => s.amount), 1);
          const maxAnomAmt = Math.max(...top5.map((s) => s.anomalyAmount), 1);
          const maxTotal = Math.max(...top5.map((s) => s.total), 1);
          const maxAnomalies = Math.max(...top5.map((s) => s.anomalies), 1);
          const groupRadar = [
            { metric: "Volume" },
            { metric: "Montant total" },
            { metric: "Anomalies" },
            { metric: "Montant suspect" },
            { metric: "Taux" },
          ].map((row) => ({
            ...row,
            ...Object.fromEntries(
              top5.map((s) => {
                let value;
                if (row.metric === "Volume") value = Math.round((s.total / maxTotal) * 100);
                else if (row.metric === "Montant total") value = Math.round((s.amount / maxAmt) * 100);
                else if (row.metric === "Anomalies") value = Math.round((s.anomalies / maxAnomalies) * 100);
                else if (row.metric === "Montant suspect") value = Math.round((s.anomalyAmount / Math.max(maxAnomAmt, 1)) * 100);
                else value = Math.min(100, Math.round(s.rate * 10));
                return [s.name.slice(0, 10), value];
              }),
            ),
          }));
          return (
            <ResponsiveContainer width="100%" height={280}>
              <RadarChart cx="50%" cy="50%" outerRadius={100} data={groupRadar}>
                <PolarGrid stroke={COLORS.grey200} />
                <PolarAngleAxis dataKey="metric" tick={{ fill: COLORS.grey600, fontSize: 11, fontWeight: 600 }} />
                <PolarRadiusAxis angle={90} domain={[0, 100]} tick={{ fill: COLORS.grey400, fontSize: 8 }} />
                {top5.map((s, i) => (
                  <Radar key={s.name} name={s.name} dataKey={s.name.slice(0, 10)} stroke={CHART_COLORS[i % CHART_COLORS.length]} fill={CHART_COLORS[i % CHART_COLORS.length]} fillOpacity={0.1} strokeWidth={2} />
                ))}
                <Legend />
                <Tooltip formatter={(v) => [`${v}/100`]} />
              </RadarChart>
            </ResponsiveContainer>
          );
        })()}
      </div>
    </div>
  );
}
