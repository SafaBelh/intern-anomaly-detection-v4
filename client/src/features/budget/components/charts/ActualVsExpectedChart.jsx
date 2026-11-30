import { memo } from "react";
import { Bar, CartesianGrid, Cell, ComposedChart, Line, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import { BUDGET_COLORS, fmt, formatEuroAmount, monthLabel } from "../erpAnalysis/ErpAnalysisModel";
import styles from "../erpAnalysis/ErpAnalysisTabs.module.css";

export const ActualVsExpectedChart = memo(function ActualVsExpectedChart({ monthly, color, emptyMessage = "Aucun réel mensuel disponible pour ce pointeur." }) {
  const data = (monthly || []).map(month => ({
    name: monthLabel(month), actual: month.actual ?? 0, expected: month.expected, status: month.status,
  }));
  const hasData = data.some(row => Number(row.actual) > 0 || row.expected != null);
  if (!hasData) return <div className={styles.emptyChart}>{emptyMessage}</div>;
  return (
    <ResponsiveContainer width="100%" height={190}>
      <ComposedChart data={data} margin={{ top: 5, right: 10, bottom: 0, left: 0 }}>
        <CartesianGrid strokeDasharray="3 3" stroke="rgba(0,0,0,.07)" />
        <XAxis dataKey="name" tick={{ fontSize: 10, fill: BUDGET_COLORS.grey400 }} />
        <YAxis tick={{ fontSize: 10, fill: BUDGET_COLORS.grey400 }} tickFormatter={fmt} />
        <Tooltip contentClassName={styles.chartTooltip} formatter={(value, name) => [formatEuroAmount(value), name === "actual" ? "Réel" : "Attendu"]} />
        <Bar dataKey="actual" radius={[4, 4, 0, 0]}>
          {data.map((row) => {
            let cellFill = color;
            if (row.status === "CRITICAL") cellFill = BUDGET_COLORS.red;
            else if (row.status === "IN_PROGRESS") cellFill = BUDGET_COLORS.warning;
            return (
              <Cell
                key={row.name}
                fill={cellFill}
                fillOpacity={row.status === "UPCOMING" ? 0.22 : 0.8}
              />
            );
          })}
        </Bar>
        <Line dataKey="expected" stroke={BUDGET_COLORS.grey600} strokeDasharray="5 4" strokeWidth={2} dot={false} connectNulls />
      </ComposedChart>
    </ResponsiveContainer>
  );
});
