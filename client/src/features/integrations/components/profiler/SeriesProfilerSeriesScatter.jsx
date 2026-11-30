import { seqColor } from "./SeriesProfilerModalUtils";
import styles from "./SeriesProfilerModal.module.css";

export function SeriesProfilerSeriesScatter({ series = [] }) {
  const width = 340;
  const height = 240;
  const pad = { l: 34, r: 12, t: 12, b: 30 };
  const innerW = width - pad.l - pad.r;
  const innerH = height - pad.t - pad.b;
  const capX = 1.2;
  const capY = 2;
  const pts = series
    .filter((s) => s.robustCv != null && s.gapCv != null)
    .map((s) => ({
      s,
      x: pad.l + (Math.min(s.robustCv, capX) / capX) * innerW,
      y: pad.t + innerH - (Math.min(s.gapCv, capY) / capY) * innerH,
      r: Math.max(4, Math.min(13, 3 + Math.sqrt(s.n))),
    }));
  const guideX = pad.l + (0.4 / capX) * innerW;
  const guideY = pad.t + innerH - (0.5 / capY) * innerH;
  const topByN = [...pts].sort((a, b) => b.s.n - a.s.n).slice(0, 4);
  return (
    <svg viewBox={`0 0 ${width} ${height}`} className={styles.scatterSvg}>
      <rect x={pad.l} y={guideY} width={guideX - pad.l} height={pad.t + innerH - guideY} className={styles.scatterGoodZone} />
      <line x1={guideX} y1={pad.t} x2={guideX} y2={pad.t + innerH} className={styles.scatterGuide} />
      <line x1={pad.l} y1={guideY} x2={width - pad.r} y2={guideY} className={styles.scatterGuide} />
      <text x={pad.l + 4} y={pad.t + innerH - 6} className={styles.scatterZoneLabel}>stables & régulières</text>
      <text x={width / 2} y={height - 6} className={styles.scatterAxisLabel} textAnchor="middle">dispersion des montants (CV robuste) →</text>
      <text x={10} y={height / 2} className={styles.scatterAxisLabel} transform={`rotate(-90 10 ${height / 2})`} textAnchor="middle">irrégularité du rythme →</text>
      {pts.map(({ s, x, y, r }) => (
        <circle key={s.key} cx={x} cy={y} r={r} fill={seqColor(s.quality / 100)} className={styles.scatterDot}>
          <title>{`${s.key}\nn=${s.n} · CV ${s.robustCv} · rythme CV ${s.gapCv} · qualité ${s.quality}`}</title>
        </circle>
      ))}
      {topByN.map(({ s, x, y, r }) => (
        <text key={s.key} x={x + r + 3} y={y + 3} className={styles.scatterPointLabel}>{String(s.key).slice(0, 14)}</text>
      ))}
    </svg>
  );
}
