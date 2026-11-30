import { Activity, Check, CheckCircle2, Sparkles } from "lucide-react";
import { SeriesProfilerCoverageDonut } from "./SeriesProfilerCoverageDonut";
import { SeriesProfilerQualityHistogram } from "./SeriesProfilerQualityHistogram";
import { SeriesProfilerRadarChart } from "./SeriesProfilerRadarChart";
import { SeriesProfilerSeriesScatter } from "./SeriesProfilerSeriesScatter";
import { SeriesProfilerSparkline } from "./SeriesProfilerSparkline";
import { SeriesProfilerTimelineChart } from "./SeriesProfilerTimelineChart";
import { cx, fmtNum, MONTHS_FR, scoreTone } from "./SeriesProfilerModalUtils";
import styles from "./SeriesProfilerModal.module.css";

export function SeriesProfilerDetail({ profile, focus, reco, applied, tenant, applyGlobal, applyTenant }) {
  if (!focus) return null;

  return (
    <div className={styles.detail}>
      {reco && (
        <div className={styles.recoBanner}>
          <div className={styles.recoIcon}><Sparkles size={16} /></div>
          <div className={styles.recoText}>
            {reco.advice?.map((line, i) => (
              <div key={line} className={i === 0 ? styles.recoMain : styles.recoLine}>{line}</div>
            ))}
          </div>
          <div className={styles.recoActions}>
            <button type="button" className={cx("btn btn-primary", styles.applyButton)} onClick={applyGlobal} disabled={applied === "global"}>
              {applied === "global" ? <Check size={13} /> : <CheckCircle2 size={13} />}
              {applied === "global" ? "Appliqué (connecteur)" : "Appliquer à tous les tenants"}
            </button>
            {tenant && (
              <button type="button" className={cx("btn", styles.applyTenantButton)} onClick={applyTenant} disabled={applied === "tenant"}>
                {applied === "tenant" ? <Check size={13} /> : null}
                {applied === "tenant" ? `Appliqué à ${tenant.label || tenant.id}` : `Uniquement pour ${tenant.label || tenant.id}`}
              </button>
            )}
          </div>
        </div>
      )}

      <div className={styles.kpiRow}>
        {[
          { label: "Score du regroupement", value: focus.score, tone: scoreTone(focus.score), big: true },
          { label: "Couverture", value: `${focus.coverage} %`, hint: "documents dans des séries viables" },
          { label: "Séries viables", value: fmtNum(focus.viableSeriesCount), hint: `sur ${fmtNum(focus.seriesCount)} séries (n ≥ 12)` },
          { label: "Qualité médiane", value: focus.medianQuality ?? "—", hint: "des séries viables" },
          { label: "CV robuste médian", value: focus.medianRobustCv ?? "—", hint: "dispersion des montants" },
          { label: "Séries saisonnières", value: fmtNum(focus.seasonalSeriesCount), hint: "force ≥ 0.3 (≥ 24 mois)" },
        ].map((kpi) => (
          <div key={kpi.label} className={cx(styles.kpi, kpi.big && styles.kpiBig)}>
            <span className={cx(styles.kpiValue, kpi.tone && styles[`text_${kpi.tone}`])}>{kpi.value}</span>
            <span className={styles.kpiLabel}>{kpi.label}</span>
            {kpi.hint && <span className={styles.kpiHint}>{kpi.hint}</span>}
          </div>
        ))}
      </div>

      <div className={styles.chartGrid}>
        <div className={styles.card}>
          <div className={styles.cardTitle}>Profil de capacité — sous-scores médians</div>
          <SeriesProfilerRadarChart subscores={focus.subscores || {}} />
        </div>
        <div className={styles.card}>
          <div className={styles.cardTitle}>Couverture des documents</div>
          <SeriesProfilerCoverageDonut inViable={focus.docsInViable || 0} total={profile.rowsAnalyzed || 0} />
        </div>
        <div className={styles.card}>
          <div className={styles.cardTitle}>Distribution de la qualité des séries</div>
          <SeriesProfilerQualityHistogram buckets={focus.qualityHistogram || []} />
        </div>
        <div className={styles.card}>
          <div className={styles.cardTitle}>Carte des séries — stabilité × régularité (taille = n)</div>
          <SeriesProfilerSeriesScatter series={focus.series || []} />
        </div>
      </div>

      <div className={styles.card}>
        <div className={styles.cardTitle}>
          <Activity size={12} /> Volume mensuel de documents ({profile.dateSpan?.from} → {profile.dateSpan?.to})
        </div>
        <SeriesProfilerTimelineChart points={profile.timeline || []} />
      </div>

      <div className={styles.card}>
        <div className={styles.cardTitle}>Séries construites par {focus.label} — top {focus.series?.length}</div>
        <div className={styles.tableScroll}>
          <table className={styles.seriesTable}>
            <thead>
              <tr>
                <th>Série</th>
                <th>n</th>
                <th>Médiane</th>
                <th>CV robuste</th>
                <th>Rythme</th>
                <th>Mois actifs</th>
                <th>Saison</th>
                <th>Tendance</th>
                <th>Qualité</th>
                <th>24 derniers mois</th>
              </tr>
            </thead>
            <tbody>
              {(focus.series || []).map((s) => {
                let trendToneClass = styles.trendFlat;
                if (s.trendDirection === "hausse") trendToneClass = styles.trendUp;
                else if (s.trendDirection === "baisse") trendToneClass = styles.trendDown;
                return (
                <tr key={s.key} className={s.n < 12 ? styles.rowFaded : undefined}>
                  <td className={cx("mono", styles.seriesKey)} title={s.verdict}>{s.key}</td>
                  <td>{s.n}</td>
                  <td>{fmtNum(s.median, 2)}</td>
                  <td className={s.robustCv > 0.5 ? styles.warnCell : undefined}>{s.robustCv ?? "—"}</td>
                  <td>
                    {s.gapMeanDays == null ? "—" : `${fmtNum(s.gapMeanDays)} j`}
                    {s.gapCv != null && (
                      <span className={cx(styles.rhythmDot, s.gapCv <= 0.5 ? styles.dotGood : styles.dotBad)} title={`CV des écarts : ${s.gapCv}`} />
                    )}
                  </td>
                  <td>{s.activeMonths}</td>
                  <td>
                    {s.seasonal ? <span className={styles.seasonBadge}>force {s.seasonalityStrength}</span> : <span className={styles.mutedCell}>—</span>}
                  </td>
                  <td>
                    <span className={cx(styles.trendBadge, trendToneClass)}>
                      {s.trendDirection}
                    </span>
                  </td>
                  <td><span className={cx(styles.qualityBadge, styles[`tone_${scoreTone(s.quality)}`])}>{s.quality}</span></td>
                  <td><SeriesProfilerSparkline points={s.sparkline} /></td>
                </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      </div>

      {focus.heatmap?.rows?.length > 0 && (
        <div className={styles.card}>
          <div className={styles.cardTitle}>Empreinte saisonnière — intensité moyenne par mois calendaire (normalisée par série)</div>
          <div className={styles.heatmap}>
            <div className={styles.heatRow}>
              <span className={styles.heatKey} />
              {MONTHS_FR.map((m) => <span key={m} className={styles.heatMonth}>{m}</span>)}
            </div>
            {focus.heatmap.rows.map((row) => (
              <div key={row.key} className={styles.heatRow}>
                <span className={cx("mono", styles.heatKey)} title={row.key}>{row.key}</span>
                {MONTHS_FR.map((month, i) => {
                  const v = (row.values || [])[i];
                  return (
                    <span
                      key={`${row.key}-${i}`}
                      className={styles.heatCell}
                      title={v == null ? "jamais actif" : `intensité ${Math.round(v * 100)} %`}
                      style={{ background: v == null ? "#f3f4f6" : `rgba(217, 79, 61,${0.1 + 0.72 * v})` }}
                    />
                  );
                })}
              </div>
            ))}
          </div>
        </div>
      )}
    </div>
  );
}
