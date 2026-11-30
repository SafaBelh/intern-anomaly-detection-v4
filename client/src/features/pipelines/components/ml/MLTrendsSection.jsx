import { Area, CartesianGrid, Cell, ComposedChart, Legend, Pie, PieChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import { COLORS } from "@/constants/colors";
import { CustomTip } from "@/shared/ui/CustomTip";
import { cssVars } from "./MLContentUtils";
import styles from "./MLContent.module.css";

const paletteClasses = [
  styles.paletteRed,
  styles.paletteInfo,
  styles.paletteSuccess,
  styles.paletteWarning,
  styles.palettePurple,
  styles.paletteTeal,
  styles.paletteOrange,
  styles.palettePink,
  styles.paletteRedMid,
];

export function MLTrendsSection({ model }) {
  return (
    <div className={styles.gridTrend}>
      <div className={`glass-card-sm ${styles.card20}`}>
        <div className={styles.cardTitleMb14}>{model.docNoun} normales vs anomalies - 12 mois</div>
        <ResponsiveContainer width="100%" height={220}>
          <ComposedChart data={model.monthlyChart} margin={{ top: 4, right: 8, bottom: 4, left: 4 }}>
            <defs>
              <linearGradient id="mlnorm2" x1="0" y1="0" x2="0" y2="1">
                <stop offset="5%" stopColor={COLORS.info} stopOpacity={0.18} />
                <stop offset="95%" stopColor={COLORS.info} stopOpacity={0} />
              </linearGradient>
              <linearGradient id="mlanom2" x1="0" y1="0" x2="0" y2="1">
                <stop offset="5%" stopColor={COLORS.red} stopOpacity={0.25} />
                <stop offset="95%" stopColor={COLORS.red} stopOpacity={0} />
              </linearGradient>
            </defs>
            <CartesianGrid strokeDasharray="3 3" stroke={COLORS.grey100} vertical={false} />
            <XAxis dataKey="m" tick={{ fontSize: 10, fill: COLORS.grey500 }} tickLine={false} axisLine={false} />
            <YAxis tick={{ fontSize: 10, fill: COLORS.grey500 }} tickLine={false} axisLine={false} />
            <Tooltip content={<CustomTip />} />
            <Legend />
            <Area type="monotone" dataKey="normal" name="Normales" stroke={COLORS.info} fill="url(#mlnorm2)" strokeWidth={2} />
            <Area type="monotone" dataKey="anomaly" name="Anomalies" stroke={COLORS.red} fill="url(#mlanom2)" strokeWidth={2} />
          </ComposedChart>
        </ResponsiveContainer>
      </div>
      <div className={`glass-card-sm ${styles.card20}`}>
        <div className={styles.cardTitleMb14}>Répartition des anomalies</div>
        {model.stats.anomalyByType.length > 0 ? (
          <>
            <ResponsiveContainer width="100%" height={130}>
              <PieChart>
                <Pie data={model.stats.anomalyByType} dataKey="count" nameKey="type" cx="50%" cy="50%" innerRadius={36} outerRadius={54} paddingAngle={3}>
                  {model.stats.anomalyByType.map((type) => <Cell key={type.type} fill={type.color} />)}
                </Pie>
                <Tooltip formatter={(v, n) => [v, n]} />
              </PieChart>
            </ResponsiveContainer>
            <div className={styles.anomalyList}>
              {model.stats.anomalyByType.map((type, i) => (
                <div key={type.type} className={`${styles.anomalyRow} ${paletteClasses[i % paletteClasses.length]}`}>
                  <div className={styles.anomalyDot} />
                  <div className={styles.anomalyName}>{type.type}</div>
                  <div className={styles.anomalyBar}>
                    <div className={styles.anomalyBarFill} {...cssVars({ "--anomaly-width": `${type.pct * 100}%` })} />
                  </div>
                  <div className={styles.anomalyCount}>{type.count} - {(type.pct * 100).toFixed(0)}%</div>
                </div>
              ))}
            </div>
          </>
        ) : (
          <div className={styles.emptyAnomaly}>Aucune anomalie détectée</div>
        )}
      </div>
    </div>
  );
}
