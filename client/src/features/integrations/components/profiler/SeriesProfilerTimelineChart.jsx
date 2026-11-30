import { fmtNum } from "./SeriesProfilerModalUtils";
import styles from "./SeriesProfilerModal.module.css";

export function SeriesProfilerTimelineChart({ points = [] }) {
  const width = 760;
  const height = 130;
  const pad = { l: 8, r: 8, t: 10, b: 20 };
  const maxDocs = Math.max(1, ...points.map((p) => p.docs));
  const innerW = width - pad.l - pad.r;
  const innerH = height - pad.t - pad.b;
  const step = points.length > 1 ? innerW / (points.length - 1) : innerW;
  const y = (docs) => pad.t + innerH - (docs / maxDocs) * innerH;
  const area =
    points.map((p, i) => `${i === 0 ? "M" : "L"}${(pad.l + i * step).toFixed(1)},${y(p.docs).toFixed(1)}`).join(" ") +
    ` L${(pad.l + (points.length - 1) * step).toFixed(1)},${pad.t + innerH} L${pad.l},${pad.t + innerH} Z`;
  const line = points.map((p, i) => `${i === 0 ? "M" : "L"}${(pad.l + i * step).toFixed(1)},${y(p.docs).toFixed(1)}`).join(" ");
  const labelEvery = Math.max(1, Math.ceil(points.length / 8));
  return (
    <svg viewBox={`0 0 ${width} ${height}`} className={styles.timelineSvg} preserveAspectRatio="none">
      <path d={area} className={styles.timelineArea} />
      <path d={line} fill="none" strokeWidth="1.8" className={styles.timelineLine} />
      {points.map((p, i) => (
        <g key={p.month}>
          {i % labelEvery === 0 && (
            <text x={pad.l + i * step} y={height - 5} className={styles.timelineLabel}>{p.month}</text>
          )}
          <rect x={pad.l + i * step - step / 2} y={pad.t} width={step} height={innerH} fill="transparent">
            <title>{`${p.month} · ${fmtNum(p.docs)} documents · ${fmtNum(p.amount)} €`}</title>
          </rect>
        </g>
      ))}
    </svg>
  );
}
