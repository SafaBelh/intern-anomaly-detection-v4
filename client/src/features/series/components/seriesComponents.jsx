import { memo } from "react";
import { T, isCommandePipeline, seriesStateMeta } from "@/features/series/utils/seriesHelpers";
import styles from "./seriesComponents.module.css";

const cx = (...classes) => classes.filter(Boolean).join(" ");

function toneClass(color) {
  switch (color) {
    case T.red:
      return styles.toneRed;
    case T.warning:
      return styles.toneWarning;
    case T.info:
      return styles.toneInfo;
    case T.success:
      return styles.toneSuccess;
    default:
      return styles.toneInk;
  }
}

function Badge({ children, color = T.red }) {
  return (
    <span className={cx(styles.badge, toneClass(color))}>
      {children}
    </span>
  );
}

function statusColorFor(stateMeta, flagged) {
  if (stateMeta.tone === "muted") return T.ink400;
  if (flagged) return T.red;
  return stateMeta.color;
}

function statusToneFor(statusColor) {
  if (statusColor === T.red) return styles.statusRed;
  if (statusColor === T.success) return styles.statusSuccess;
  return styles.statusMuted;
}

function commandStatusFor(series, flagged) {
  if (!series.status) return flagged ? "Alerte" : "OK";
  return series.status === "ON_TRACK" ? "OK" : "Alerte";
}

function metricsForSeries({ cv, flagged, isCommand, mu, n, series, sigma, tolerancePct }) {
  if (isCommand) {
    return [
      { label: "commandes", val: n },
      { label: "moy", val: `€${mu.toLocaleString("fr-FR", { minimumFractionDigits: 0 })}`, mono: true },
      { label: "total", val: `€${(series.totalCommandes ?? mu * n).toLocaleString("fr-FR", { minimumFractionDigits: 0 })}`, mono: true },
      { label: "statut", val: commandStatusFor(series, flagged), mono: true, color: flagged ? T.red : undefined },
    ];
  }
  return [
    { label: "factures", val: n },
    { label: "moy", val: `€${mu.toLocaleString("fr-FR", { minimumFractionDigits: 0 })}`, mono: true },
    { label: "σ", val: `€${sigma.toLocaleString("fr-FR", { minimumFractionDigits: 0 })}`, mono: true },
    { label: "CV", val: `${(cv * 100).toFixed(1)}%`, mono: true, color: flagged ? T.red : undefined },
    { label: "tol", val: `${tolerancePct}%`, mono: true, color: flagged ? T.red : undefined },
  ];
}

export function StatPill({ label, value, color = T.ink700 }) {
  return (
    <div className={cx(styles.statPill, toneClass(color))}>
      <span className={styles.statPillLabel}>
        {label}
      </span>
      <span className={styles.statPillValue}>
        {value}
      </span>
    </div>
  );
}

export const SeriesCard = memo(function SeriesCard({ series, pipeline }) {
  const cv = series.cv ?? 0;
  const flagged = series.flagged ?? (cv > 0.25 || (series.n ?? 0) < 3);
  const mu = series.mu ?? 0;
  const n = series.n ?? 0;
  const sigma = series.sigma ?? 0;
  const tolerancePct = series.tolerance_pct ?? pipeline?.tolerancePct ?? 10;
  const isCommand = series.isCommandSeries || isCommandePipeline(pipeline);
  const stateMeta = seriesStateMeta(series.state);

  const statusTone = statusToneFor(statusColorFor(stateMeta, flagged));
  const metrics = metricsForSeries({ cv, flagged, isCommand, mu, n, series, sigma, tolerancePct });

  return (
    <div
      className={cx(styles.seriesCard, stateMeta.tone === "muted" && styles.paused, flagged && styles.flagged)}
    >
      <div className={cx(styles.statusDot, statusTone)} />

      <div className={styles.cardMain}>
        <div className={styles.cardHeader}>
          <span className={cx(styles.seriesName, stateMeta.tone === "muted" && styles.seriesNamePaused)}>
            {series.name || series.id}
          </span>
          <Badge color={stateMeta.color}>{stateMeta.label}</Badge>
          {flagged && <Badge color={T.red}>Flag</Badge>}
          {series.high_cv && <Badge color={T.warning}>CV élevé</Badge>}
          {series.low_volume && <Badge color={T.info}>Faible vol.</Badge>}
        </div>

        <div className={styles.metricsRow}>
          {/* Commande = spend series: commandes / moy / total / statut. No
              "budget" stat — official budget lives in the ERP tabs. */}
          {metrics.map((m) => (
            <div key={m.label} className={styles.metric}>
              <span className={cx(styles.metricValue, m.mono && styles.metricValueMono, m.color === T.red && styles.metricValueRed)}>
                {m.val}
              </span>
              <span className={styles.metricLabel}>
                {m.label}
              </span>
            </div>
          ))}
        </div>
      </div>

    </div>
  );
});

export function SectionTitle({ children, icon }) {
  return (
    <div className={styles.sectionTitle}>
      {icon && <span className={styles.sectionIcon}>{icon}</span>}
      {children}
    </div>
  );
}
