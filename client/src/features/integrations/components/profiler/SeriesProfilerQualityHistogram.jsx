import { SEQ_RAMP } from "./SeriesProfilerModalUtils";
import styles from "./SeriesProfilerModal.module.css";

export function SeriesProfilerQualityHistogram({ buckets = [] }) {
  const max = Math.max(1, ...buckets.map((b) => b.count));
  const width = 300;
  const height = 130;
  const pad = { l: 6, r: 6, t: 16, b: 20 };
  const bw = (width - pad.l - pad.r) / buckets.length;
  return (
    <svg viewBox={`0 0 ${width} ${height}`} className={styles.histSvg}>
      {buckets.map((b, i) => {
        const h = Math.max(2, ((height - pad.t - pad.b) * b.count) / max);
        const x = pad.l + i * bw + 5;
        const y = height - pad.b - h;
        return (
          <g key={b.label}>
            <rect x={x} y={y} width={bw - 10} height={h} rx="4" fill={SEQ_RAMP[i]}>
              <title>{`Qualité ${b.label} : ${b.count} série(s)`}</title>
            </rect>
            <text x={x + (bw - 10) / 2} y={y - 4} className={styles.histCount}>{b.count}</text>
            <text x={x + (bw - 10) / 2} y={height - 7} className={styles.histLabel}>{b.label}</text>
          </g>
        );
      })}
      <line x1={pad.l} y1={height - pad.b} x2={width - pad.r} y2={height - pad.b} className={styles.histBaseline} />
    </svg>
  );
}
