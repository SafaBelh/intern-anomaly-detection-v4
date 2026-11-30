import { memo } from "react";
import { Bar, BarChart, CartesianGrid, Legend, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import { BUDGET_COLORS, MONTHS_FR, fmt, formatEuroAmount } from "../erpAnalysis/ErpAnalysisModel";
import styles from "../erpAnalysis/ErpAnalysisTabs.module.css";

const HISTORY_PALETTE = ["#9CA1AB", "#8B5CF6", "#14B8A6", "#3B82F6"];

export const SeasonalityHistoryChart = memo(function SeasonalityHistoryChart({ history, monthly, emptyMessage = "Historique insuffisant pour calculer une saisonnalité." }) {
  const labels = (monthly || []).map(month => MONTHS_FR[(month.month || 1) - 1]);
  if (!history || history.length === 0) return <div className={styles.emptyChart}>{emptyMessage}</div>;
  const data = labels.map((name, index) => {
    const row = { name };
    history.forEach(item => { row[item.label] = (item.values || [])[index] ?? 0; });
    return row;
  });
  return (
    <ResponsiveContainer width="100%" height={170}>
      <BarChart data={data} margin={{ top: 5, right: 10, bottom: 0, left: 0 }}>
        <CartesianGrid strokeDasharray="3 3" stroke="rgba(0,0,0,.07)" />
        <XAxis dataKey="name" tick={{ fontSize: 10, fill: BUDGET_COLORS.grey400 }} />
        <YAxis tick={{ fontSize: 10, fill: BUDGET_COLORS.grey400 }} tickFormatter={fmt} />
        <Tooltip contentClassName={styles.chartTooltip} formatter={value => formatEuroAmount(value)} />
        <Legend className={styles.legend} />
        {history.map((item, index) => (
          <Bar
            key={item.label}
            dataKey={item.label}
            radius={[3, 3, 0, 0]}
            fill={item.ignored ? BUDGET_COLORS.grey300 : HISTORY_PALETTE[index % HISTORY_PALETTE.length]}
            fillOpacity={item.ignored ? 0.4 : 0.75}
          />
        ))}
      </BarChart>
    </ResponsiveContainer>
  );
});
