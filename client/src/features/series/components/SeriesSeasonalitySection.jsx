import { useState } from "react";
import { Bar, BarChart, CartesianGrid, ReferenceLine, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import { T } from "@/features/series/utils/seriesHelpers";
import { SectionTitle } from "@/features/series/components/seriesComponents";
import styles from "./SeriesDetailModal.module.css";

const cx = (...names) => names.filter(Boolean).join(" ");

export function SeriesSeasonalitySection({ monthlyData, mu }) {
  const [seasonTab, setSeasonTab] = useState("monthly");

  return (
    <div className={styles.card}>
      <SectionTitle>Analyse de saisonnalité</SectionTitle>
      <div className={styles.seasonTabs}>
        {[["monthly", "Par mois"], ["quarterly", "Par trimestre"]].map(([id, label]) => (
          <button
            key={id}
            onClick={() => setSeasonTab(id)}
            className={cx(styles.seasonTab, seasonTab === id && styles.seasonTabActive)}
          >
            {label}
          </button>
        ))}
      </div>

      {seasonTab === "monthly" ? (
        <>
          <ResponsiveContainer width="100%" height={165}>
            <BarChart data={monthlyData} margin={{ top: 5, right: 10, bottom: 0, left: 0 }}>
              <CartesianGrid strokeDasharray="3 3" stroke="#F0EEE8" />
              <XAxis dataKey="name" tick={{ fontSize: 10, fill: T.ink400 }} />
              <YAxis tick={{ fontSize: 10, fill: T.ink400 }} tickFormatter={(v) => `€${v.toLocaleString("fr-FR")}`} />
              <Tooltip formatter={(v) => [`€${Number(v).toFixed(2)}`, "Moyenne"]} />
              <ReferenceLine
                y={mu}
                stroke={T.red}
                strokeDasharray="5 5"
                strokeWidth={1.5}
                label={{ value: "μ", position: "right", fontSize: 10, fill: T.red }}
              />
              <Bar dataKey="mu" fill={T.red} fillOpacity={0.65} radius={[4, 4, 0, 0]} />
            </BarChart>
          </ResponsiveContainer>
          <div className={styles.monthlyGrid}>
            {monthlyData.map((m) => (
              <div key={m.name} className={styles.monthlyCell}>
                <div className={styles.monthlyName}>{m.name}</div>
                <div className={styles.monthlyValue}>€{Math.round(m.mu).toLocaleString("fr-FR")}</div>
              </div>
            ))}
          </div>
        </>
      ) : (
        <ResponsiveContainer width="100%" height={165}>
          <BarChart
            data={[0, 3, 6, 9].map((start, i) => ({
              name: `Q${i + 1}`,
              mu: Math.round((monthlyData[start].mu + monthlyData[start + 1].mu + monthlyData[start + 2].mu) / 3),
            }))}
          >
            <CartesianGrid strokeDasharray="3 3" stroke="#F0EEE8" />
            <XAxis dataKey="name" tick={{ fontSize: 10, fill: T.ink400 }} />
            <YAxis tick={{ fontSize: 10, fill: T.ink400 }} tickFormatter={(v) => `€${v.toLocaleString("fr-FR")}`} />
            <Tooltip formatter={(v) => [`€${Number(v).toFixed(2)}`, "Moyenne"]} />
            <Bar dataKey="mu" fill={T.red} fillOpacity={0.65} radius={[4, 4, 0, 0]} />
          </BarChart>
        </ResponsiveContainer>
      )}
    </div>
  );
}
