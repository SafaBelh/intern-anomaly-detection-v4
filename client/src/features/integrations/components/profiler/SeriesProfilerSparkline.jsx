import styles from "./SeriesProfilerModal.module.css";

export function SeriesProfilerSparkline({ points = [], width = 96, height = 26 }) {
  if (!points.length) return <span className={styles.sparkEmpty}>—</span>;
  const step = points.length > 1 ? width / (points.length - 1) : width;
  const path = points
    .map((v, i) => `${i === 0 ? "M" : "L"}${(i * step).toFixed(1)},${(height - 3 - (v ?? 0) * (height - 6)).toFixed(1)}`)
    .join(" ");
  return (
    <svg width={width} height={height} className={styles.spark}>
      <path d={path} fill="none" strokeWidth="1.6" className={styles.sparkPath} />
    </svg>
  );
}
