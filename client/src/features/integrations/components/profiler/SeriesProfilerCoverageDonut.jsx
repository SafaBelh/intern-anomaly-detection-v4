import { cx, fmtNum } from "./SeriesProfilerModalUtils";
import styles from "./SeriesProfilerModal.module.css";

export function SeriesProfilerCoverageDonut({ inViable = 0, total = 0 }) {
  const size = 170;
  const r = 58;
  const c = size / 2;
  const circ = 2 * Math.PI * r;
  const share = total > 0 ? inViable / total : 0;
  return (
    <div className={styles.donutWrap}>
      <svg viewBox={`0 0 ${size} ${size}`} className={styles.donutSvg}>
        <circle cx={c} cy={c} r={r} fill="none" strokeWidth="18" className={styles.donutRest}>
          <title>{`Hors séries viables : ${fmtNum(total - inViable)} documents`}</title>
        </circle>
        <circle
          cx={c}
          cy={c}
          r={r}
          fill="none"
          strokeWidth="18"
          className={styles.donutMain}
          strokeDasharray={`${(share * circ).toFixed(1)} ${circ.toFixed(1)}`}
          strokeLinecap={share > 0 && share < 1 ? "butt" : "round"}
          transform={`rotate(-90 ${c} ${c})`}
        >
          <title>{`Dans des séries viables : ${fmtNum(inViable)} documents`}</title>
        </circle>
        <text x={c} y={c - 4} className={styles.donutHero}>{Math.round(share * 100)} %</text>
        <text x={c} y={c + 14} className={styles.donutHeroLabel}>couverture</text>
      </svg>
      <div className={styles.donutLegend}>
        <span className={styles.legendItem}>
          <span className={cx(styles.legendSwatch, styles.swatchMain)} /> Suivis en séries viables · <b>{fmtNum(inViable)}</b>
        </span>
        <span className={styles.legendItem}>
          <span className={cx(styles.legendSwatch, styles.swatchRest)} /> Hors séries viables · <b>{fmtNum(total - inViable)}</b>
        </span>
      </div>
    </div>
  );
}
