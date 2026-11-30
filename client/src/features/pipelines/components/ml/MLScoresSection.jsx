import { Bar, BarChart, CartesianGrid, Cell, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import { COLORS } from "@/constants/colors";
import { cssVars, formatAnomalyType } from "./MLContentUtils";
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

export function MLScoresSection({ model }) {
  return (
    <div className={styles.gridTwoMb24}>
      <div className={`glass-card-sm ${styles.card20}`}>
        <div className={styles.cardTitleMb4}>Distribution des scores d'anomalie</div>
        <div className={styles.scoreSubtitle}>Score ML - plus haut = plus certain</div>
        <ResponsiveContainer width="100%" height={190}>
          <BarChart data={model.scoreDistrib} margin={{ top: 4, right: 8, bottom: 4, left: 4 }}>
            <CartesianGrid strokeDasharray="3 3" stroke={COLORS.grey100} vertical={false} />
            <XAxis dataKey="range" tick={{ fontSize: 9, fill: COLORS.grey500 }} tickLine={false} />
            <YAxis tick={{ fontSize: 9, fill: COLORS.grey500 }} tickLine={false} axisLine={false} />
            <Tooltip />
            <Bar dataKey="count" name={model.docNoun} radius={[6, 6, 0, 0]}>
              {model.scoreDistrib.map((bucket) => {
                let fill = COLORS.success;
                if (bucket.mid > 90) fill = COLORS.red;
                else if (bucket.mid > 80) fill = COLORS.warning;
                return <Cell key={bucket.range} fill={fill} />;
              })}
            </Bar>
          </BarChart>
        </ResponsiveContainer>
      </div>
      <div className={`glass-card-sm ${styles.card20}`}>
        <div className={styles.cardTitleMb12}>Paramètres actifs</div>
        <div className={styles.paramsList}>
          {[
            { label: "Méthode", val: "Écart habituel", mono: false },
            { label: "Règle", val: "Médiane + écart habituel", mono: true },
            { label: `Minimum ${model.docNounLower}`, val: Math.max(3, Math.round(model.stats.kFactor)).toLocaleString("fr-FR"), mono: true },
            { label: "Tolérance", val: `${model.p?.tolerancePct ?? 10}%`, mono: true },
            { label: "Connecteur", val: model.p?.connector || "-", mono: false },
            { label: "Fréquence", val: model.p?.freq === "manual" ? "Manuelle" : model.p?.freq || "-", mono: false },
          ].map(({ label, val, mono }) => (
            <div key={label} className={styles.paramRow}>
              <span className={styles.paramLabel}>{label}</span>
              <span className={`${styles.paramValue} ${mono ? styles.paramValueMono : ""}`}>{val}</span>
            </div>
          ))}
        </div>
        <div className={styles.scoreBars}>
          {model.stats.anomalyByType.map((type, i) => {
            const pctScore = (type.pct * 100).toFixed(0);
            return (
              <div key={type.type} className={paletteClasses[i % paletteClasses.length]}>
                <div className={styles.scoreRowHeader}>
                  <span className={styles.scoreName}>{formatAnomalyType(type.type)}</span>
                  <span className={styles.scorePct}>{pctScore}%</span>
                </div>
                <div className={styles.scoreTrack}>
                  <div className={styles.scoreFill} {...cssVars({ "--score-width": `${pctScore}%` })} />
                </div>
              </div>
            );
          })}
        </div>
      </div>
    </div>
  );
}
