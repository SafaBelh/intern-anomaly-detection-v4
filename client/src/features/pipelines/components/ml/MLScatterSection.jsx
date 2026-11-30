import { CartesianGrid, Legend, ResponsiveContainer, Scatter, ScatterChart, Tooltip, XAxis, YAxis, ZAxis } from "recharts";
import { COLORS } from "@/constants/colors";
import { formatCompactEuro, formatEuro } from "@/utils/formatters";
import styles from "./MLContent.module.css";

function MLScatterTooltip({ active, payload }) {
  if (!active || !payload?.length) return null;
  const d = payload[0]?.payload;
  return (
    <div className={styles.tooltip}>
      <div className={`${styles.tooltipTitle} ${d?.isAnomaly ? styles.tooltipTitleAnomaly : styles.tooltipTitleNormal}`}>
        {d?.isAnomaly ? "Anomalie" : "Normal"}
      </div>
      <div className={styles.tooltipValue}>{formatEuro(Math.round(d?.y || 0))}</div>
    </div>
  );
}

export function MLScatterSection({ model }) {
  return (
    <div className={`glass-card-sm ${styles.scatterCard}`}>
      <div className={styles.cardTitleMb12}>Normaux (rouge) vs Anomalies (orange)</div>
      <ResponsiveContainer width="100%" height={220}>
        <ScatterChart margin={{ top: 8, right: 8, bottom: 8, left: 8 }}>
          <CartesianGrid strokeDasharray="3 3" stroke={COLORS.grey100} />
          <XAxis dataKey="x" type="number" name="Index" tick={{ fontSize: 10, fill: COLORS.grey500 }} tickLine={false} axisLine={false} />
          <YAxis dataKey="y" type="number" name="Montant" tickFormatter={(v) => formatCompactEuro(Math.round(v))} tick={{ fontSize: 10, fill: COLORS.grey500 }} tickLine={false} axisLine={false} />
          <ZAxis range={[28, 28]} />
          <Tooltip
            cursor={{ strokeDasharray: "3 3" }}
            content={<MLScatterTooltip />}
          />
          <Scatter name="Normal" data={model.stats.scatter.filter((d) => !d.isAnomaly)} fill={COLORS.red} fillOpacity={0.5} />
          <Scatter name="Anomalie" data={model.stats.scatter.filter((d) => d.isAnomaly)} fill={COLORS.warning} fillOpacity={0.9} shape="diamond" />
          <Legend />
        </ScatterChart>
      </ResponsiveContainer>
    </div>
  );
}
