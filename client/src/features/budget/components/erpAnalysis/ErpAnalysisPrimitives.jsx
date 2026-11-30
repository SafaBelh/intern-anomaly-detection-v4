import { memo } from "react";
import { barWidthClass, toneClass } from "./ErpAnalysisModel";
import styles from "./ErpAnalysisTabs.module.css";

export const Kpi = memo(function Kpi({ label, value, sub, accent }) {
  return (
    <div className={styles.kpi}>
      <span className={styles.kpiLabel}>{label}</span>
      <div className={`${styles.kpiValue} ${toneClass(accent)}`}>{value}</div>
      {sub && <div className={styles.kpiSub}>{sub}</div>}
    </div>
  );
});

export const Panel = memo(function Panel({ children, className = "" }) {
  return <div className={`${styles.panel} ${className}`}>{children}</div>;
});

export const Pill = memo(function Pill({ meta }) {
  return (
    <span className={`${styles.pill} ${toneClass(meta.color)}`}>
      <span className={styles.pillDot} />
      {meta.label}
    </span>
  );
});

export const MiniBar = memo(function MiniBar({ pct, exceeded }) {
  let barToneClass = styles.barSuccess;
  if (exceeded) barToneClass = styles.barRed;
  else if (pct > 95) barToneClass = styles.barWarning;
  return (
    <div className={styles.miniBar}>
      <div className={`${styles.miniBarFill} ${barWidthClass(pct)} ${barToneClass}`} />
    </div>
  );
});

export function SectionTitle({ children }) {
  return <div className={styles.sectionTitle}>{children}</div>;
}

export function FragmentRow({ children }) {
  return <>{children}</>;
}
