import { Bar, BarChart, CartesianGrid, Cell, LabelList, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import { COLORS } from "@/constants/colors";
import styles from "./MLContent.module.css";

export function MLGroupAnalysisSection({ model }) {
  return (
    <div className={styles.gridTwoMb24}>
      <div className={`glass-card-sm ${styles.card20}`}>
        <div className={styles.cardTitleMb12}>Volume de {model.docNounLower}</div>
        <ResponsiveContainer width="100%" height={200}>
          <BarChart data={model.supplierMap} layout="vertical" margin={{ top: 4, right: 40, bottom: 4, left: 4 }}>
            <CartesianGrid strokeDasharray="3 3" stroke={COLORS.grey100} horizontal={false} />
            <XAxis type="number" tick={{ fontSize: 10, fill: COLORS.grey500 }} tickLine={false} axisLine={false} />
            <YAxis type="category" dataKey="name" tick={{ fontSize: 10, fill: COLORS.grey700, fontWeight: 600 }} tickLine={false} axisLine={false} width={80} />
            <Tooltip />
            <Bar dataKey="count" name={model.docNoun} radius={[0, 6, 6, 0]}>
              {model.supplierMap.map((supplier) => <Cell key={supplier.name} fill={supplier.color} />)}
              <LabelList dataKey="count" position="right" className={styles.chartLabel10} />
            </Bar>
          </BarChart>
        </ResponsiveContainer>
      </div>
      <div className={`glass-card-sm ${styles.card20}`}>
        <div className={styles.cardTitleMb12}>Taux d'anomalies par groupe (série)</div>
        <ResponsiveContainer width="100%" height={200}>
          <BarChart data={model.supplierAnomalyRates} margin={{ top: 4, right: 8, bottom: 4, left: 4 }}>
            <CartesianGrid strokeDasharray="3 3" stroke={COLORS.grey100} vertical={false} />
            <XAxis dataKey="name" tick={{ fontSize: 9, fill: COLORS.grey600 }} tickLine={false} />
            <YAxis unit="%" tick={{ fontSize: 9, fill: COLORS.grey500 }} tickLine={false} axisLine={false} />
            <Tooltip formatter={(v) => [`${v}%`, "Taux anomalies"]} />
            <Bar dataKey="rate" name="Taux %" radius={[6, 6, 0, 0]}>
              {model.supplierAnomalyRates.map((supplier) => {
                let fill = COLORS.success;
                if (supplier.rate > 3) fill = COLORS.red;
                else if (supplier.rate > 1.5) fill = COLORS.warning;
                return <Cell key={supplier.name} fill={fill} />;
              })}
              <LabelList dataKey="rate" position="top" formatter={(v) => `${v}%`} className={styles.chartLabel9} />
            </Bar>
          </BarChart>
        </ResponsiveContainer>
      </div>
    </div>
  );
}
