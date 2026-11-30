import { SUBSCORE_DEFS } from "./SeriesProfilerModalUtils";
import styles from "./SeriesProfilerModal.module.css";

export function SeriesProfilerRadarChart({ subscores = {} }) {
  const size = 230;
  const cx0 = size / 2;
  const cy0 = size / 2 + 4;
  const radius = 76;
  const points = SUBSCORE_DEFS.map((def, i) => {
    const angle = (Math.PI * 2 * i) / SUBSCORE_DEFS.length - Math.PI / 2;
    const v = Math.max(0, Math.min(1, Number(subscores[def.id] ?? 0)));
    const lx = cx0 + Math.cos(angle) * (radius + 18);
    let textAnchor = "end";
    if (Math.abs(lx - cx0) < 8) {
      textAnchor = "middle";
    } else if (lx > cx0) {
      textAnchor = "start";
    }
    return {
      def,
      x: cx0 + Math.cos(angle) * radius * v,
      y: cy0 + Math.sin(angle) * radius * v,
      lx,
      ly: cy0 + Math.sin(angle) * (radius + 18),
      ax: cx0 + Math.cos(angle) * radius,
      ay: cy0 + Math.sin(angle) * radius,
      textAnchor,
      v,
    };
  });
  const polygon = points.map((p) => `${p.x.toFixed(1)},${p.y.toFixed(1)}`).join(" ");
  return (
    <svg viewBox={`0 0 ${size} ${size}`} className={styles.radarSvg}>
      {[0.25, 0.5, 0.75, 1].map((r) => (
        <polygon
          key={r}
          points={SUBSCORE_DEFS.map((_, i) => {
            const a = (Math.PI * 2 * i) / SUBSCORE_DEFS.length - Math.PI / 2;
            return `${(cx0 + Math.cos(a) * radius * r).toFixed(1)},${(cy0 + Math.sin(a) * radius * r).toFixed(1)}`;
          }).join(" ")}
          className={styles.radarRing}
        />
      ))}
      {points.map((p) => <line key={p.def.id} x1={cx0} y1={cy0} x2={p.ax} y2={p.ay} className={styles.radarAxis} />)}
      <polygon points={polygon} className={styles.radarShape}>
        <title>{SUBSCORE_DEFS.map((d) => `${d.label}: ${(subscores[d.id] ?? 0).toFixed?.(2) ?? subscores[d.id]}`).join(" · ")}</title>
      </polygon>
      {points.map((p) => (
        <circle key={p.def.id} cx={p.x} cy={p.y} r={3} className={styles.radarDot}>
          <title>{`${p.def.label} : ${p.v.toFixed(2)} — ${p.def.hint}`}</title>
        </circle>
      ))}
      {points.map((p) => (
        <text
          key={p.def.id}
          x={p.lx}
          y={p.ly}
          className={styles.radarLabel}
          textAnchor={p.textAnchor}
        >
          {p.def.short} {p.v.toFixed(2)}
        </text>
      ))}
    </svg>
  );
}
