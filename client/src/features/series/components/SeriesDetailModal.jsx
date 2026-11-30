import { useState, useEffect, useMemo } from "react";
import { createPortal } from "react-dom";
import { Clock, TrendingUp, X } from "lucide-react";
import { Bar, BarChart, CartesianGrid, Line, LineChart, ReferenceLine, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import { wsAPI, wsStore } from "@/features/pipelines/api/PipelineWorkspaceApi";
import { T, isCommandePipeline, rhythmLabel, seriesStateMeta } from "@/features/series/utils/seriesHelpers";
import { SectionTitle, StatPill } from "@/features/series/components/seriesComponents";
import { SeriesCommandDetailDrawer } from "@/features/series/components/SeriesCommandDetailDrawer";
import { SeriesForecastGrid } from "@/features/series/components/SeriesForecastGrid";
import { SeriesSeasonalitySection } from "@/features/series/components/SeriesSeasonalitySection";
import { logError } from "@/shared/utils/logError";
import styles from "./SeriesDetailModal.module.css";

const cx = (...names) => names.filter(Boolean).join(" ");

export function SeriesDetailModal({ series, pipeline, onClose }) {
  const mu = series.mu || 0;
  const sigma = series.sigma || 0;
  const cv = series.cv || 0;
  const n = series.n || 0;
  const isCommand = series.isCommandSeries || isCommandePipeline(pipeline);
  const tolerancePct = series.tolerance_pct ?? pipeline?.tolerancePct ?? 10;
  const toleranceDays = series.tolerance_days ?? pipeline?.toleranceDays ?? 10;
  const stateMeta = seriesStateMeta(series.state);
  const minBound = mu * (1 - tolerancePct / 100);
  const maxBound = mu * (1 + tolerancePct / 100);
  const monthlyMuMap = useMemo(() => series.monthlyMuMap || {}, [series.monthlyMuMap]);
  // Seasonal envelope is computed by the backend (series DTO seasonalLow/High); the
  // UI only renders it. No client-side min/max/threshold recompute. (backend-only rule)
  const isSeasonal = series.use_seasonality === true || series.useSeasonality === true;
  const seasonalMinBound = series.seasonal_low ?? series.seasonalLow ?? minBound;
  const seasonalMaxBound = series.seasonal_high ?? series.seasonalHigh ?? maxBound;
  // Chart-ready 12-month profile comes from the backend (series.monthly_profile,
  // missing months already interpolated). Fall back to raw monthlyMu only if absent.
  const monthlyProfile = series.monthly_profile ?? series.monthlyProfile ?? null;
  const monthlyData = useMemo(() => {
    const months = ["Jan", "Fév", "Mar", "Avr", "Mai", "Jun", "Jul", "Aoû", "Sep", "Oct", "Nov", "Déc"];
    return months.map((name, i) => ({
      name,
      mu: monthlyProfile ? (monthlyProfile[i] ?? mu) : (monthlyMuMap[String(i + 1)] ?? mu),
    }));
  }, [monthlyProfile, monthlyMuMap, mu]);

  // Real engine forecast (no fabricated history): the chart and the rhythm
  // gaps both come from /pipelines/{pid}/series/{sid}/forecast.
  const [forecastItems, setForecastItems] = useState(null);
  useEffect(() => {
    if (isCommand || !pipeline?.id || !series?.id) { setForecastItems([]); return; }
    let live = true;
    setForecastItems(null);
    wsStore.activePipelineId = pipeline.id;
    // Admin impersonation: forecast must be fetched in the pipeline's tenant.
    if (pipeline.tenantId) wsStore.activeTenantId = pipeline.tenantId;
    wsAPI.getForecast(series.id)
      .then(res => {
        if (!live) return;
        const items = res?.forecast || res?.items || res?.content || (Array.isArray(res) ? res : []);
        setForecastItems(items);
      })
      .catch((error) => { logError("seriesDetail.loadForecast", error); if (live) setForecastItems([]); });
    return () => { live = false; };
  }, [isCommand, pipeline?.id, pipeline?.tenantId, series?.id]);

  const timeSeriesData = useMemo(() => {
    const fromForecast = (forecastItems || []).map(f => ({
      date: String(f.date || "").slice(0, 10),
      amt: Math.max(0, Math.round(((f.expectedAmount ?? f.expected ?? f.amount ?? f.mu ?? 0)) * 100) / 100),
    }));
    // Forecast endpoint can be empty for a freshly-built series → the chart
    // would be flat at 0. Fall back to the real monthly profile (μ par mois)
    // so "Montants dans le temps" reflects actual amounts.
    if (fromForecast.some(d => d.amt > 0)) return fromForecast;
    // Fall back to the backend-computed monthly profile (already interpolated).
    const names = ["Jan", "Fév", "Mar", "Avr", "Mai", "Jun", "Jul", "Aoû", "Sep", "Oct", "Nov", "Déc"];
    if (!monthlyProfile) return fromForecast;
    return names.map((nm, i) => ({ date: nm, amt: Math.max(0, monthlyProfile[i] ?? 0) }));
  }, [forecastItems, monthlyProfile]);

  const rhythmData = useMemo(() => {
    const median = series.median_gap_days || series.medianGapDays || series.rhythm_days || 30;
    const dates = (forecastItems || [])
      .map(f => new Date(f.date))
      .filter(d => !Number.isNaN(+d))
      .sort((a, b) => a - b);
    const gaps = [];
    for (let i = 1; i < dates.length; i++) {
      const diff = Math.round((dates[i] - dates[i - 1]) / 86400000);
      if (Number.isFinite(diff) && diff > 0) gaps.push(diff);
    }
    return gaps.map((gap, i) => ({ idx: i + 1, gap, median }));
  }, [forecastItems, series]);

  const medianGap = rhythmData[0]?.median || series.median_gap_days || series.rhythm_days || 30;
  const detectedRhythm = series.rhythm || series.frequencyLabel || rhythmLabel(medianGap);

  const expectedInvoiceDays = useMemo(() => {
    const baseDay = series.expected_day || series.expectedInvoiceDay || series.dayOfMonth || 15;
    return Array.from({ length: 12 }, () => Math.min(28, Math.max(1, Number(baseDay) || 15)));
  }, [series]);

  // Commande monthly behavior is not included in the series list payload; fetch it
  // so the drawer charts are populated instead of empty. (#2)
  const [cmdBehavior, setCmdBehavior] = useState(null);
  useEffect(() => {
    if (!isCommand || !pipeline?.id || !series?.id) { setCmdBehavior(null); return; }
    let live = true;
    wsStore.activePipelineId = pipeline.id;
    if (pipeline.tenantId) wsStore.activeTenantId = pipeline.tenantId;
    wsAPI.getMonthlyBehavior(series.id)
      .then(rows => { if (live) setCmdBehavior(Array.isArray(rows) ? rows : []); })
      .catch((error) => { logError("seriesDetail.loadMonthlyBehavior", error); if (live) setCmdBehavior([]); });
    return () => { live = false; };
  }, [isCommand, pipeline?.id, pipeline?.tenantId, series?.id]);

  const commandMonthlyData = useMemo(() => {
    const source = (cmdBehavior && cmdBehavior.length > 0) ? cmdBehavior : series.monthlyBehavior;
    if (Array.isArray(source) && source.length > 0) {
      const names = ["Jan", "Fév", "Mar", "Avr", "Mai", "Jun", "Jul", "Aoû", "Sep", "Oct", "Nov", "Déc"];
      return source.map((m) => ({
        month: typeof m.month === "number" ? names[m.month - 1] : m.month,
        histCount: m.histCount ?? m.historicalCount ?? 0,
        currentCount: m.currentCount ?? 0,
        histAmount: m.histAmount ?? m.historicalAmount ?? 0,
        currentAmount: m.currentAmount ?? 0,
        countRatio: m.countRatio ?? 0,
        amountRatio: m.amountRatio ?? 0,
        countAlert: !!(m.countAlert ?? m.volumeAlert),
        amountAlert: !!m.amountAlert,
      }));
    }
    if (Array.isArray(series.monthlyStats) && series.monthlyStats.length > 0) return series.monthlyStats;
    return [];
  }, [series, cmdBehavior]);
  const commandAlerts = useMemo(() => commandMonthlyData.filter(m => m.countAlert || m.amountAlert), [commandMonthlyData]);

  if (isCommand) {
    const drawer = (
      <SeriesCommandDetailDrawer
        series={series}
        pipeline={pipeline}
        onClose={onClose}
        n={n}
        mu={mu}
        commandAlerts={commandAlerts}
        commandMonthlyData={commandMonthlyData}
      />
    );

    return createPortal(drawer, document.body);
  }

  const referenceLabel = isSeasonal ? "Réf. saisonnière" : "Moyenne μ";
  const referenceValue = isSeasonal
    ? `€${Math.round(seasonalMinBound).toLocaleString("fr-FR")}–€${Math.round(seasonalMaxBound).toLocaleString("fr-FR")}`
    : `€${mu.toLocaleString("fr-FR", { minimumFractionDigits: 0 })}`;
  const toleranceValue = `${tolerancePct}%`;
  const thresholdLabel = "Tolérance";
  const thresholdValue = toleranceValue;
  const thresholdColor = T.warning;
  const minThreshold = isSeasonal ? seasonalMinBound : minBound;
  const maxThreshold = isSeasonal ? seasonalMaxBound : maxBound;
  const minLabel = isSeasonal ? "Seuil min (saison)" : "Seuil min";
  const maxLabel = isSeasonal ? "Seuil max (saison)" : "Seuil max";

  const drawer = (
    <div className={styles.overlay}>
      <button type="button" className={styles.overlayBackdrop} aria-label="Fermer" onClick={onClose} />
      <dialog open className={cx(styles.drawer, styles.drawerAnimated)}>
        <div className={cx(styles.header, styles.headerFixed)}>
          <div className={styles.headerMain}>
            <div className={cx(styles.statusDot, stateMeta.tone === "muted" ? styles.statusInactive : styles.statusSuccess)} />
            <div>
              <div className={styles.title}>
                {series.name || series.id}
              </div>
              <div className={styles.subtitle}>
                <span className={styles.subtitleStrong}>{pipeline?.name}</span>
                <span className={styles.dotSeparator}>·</span>
                <span>{pipeline?.connector}</span>
              </div>
            </div>
          </div>
          <button
            onClick={onClose}
            aria-label="Fermer"
            className={styles.closeButton}
          >
            <X size={14} color={T.ink500} />
          </button>
        </div>

        <div className={styles.body}>

          <div className={styles.pillStrip}>
            <StatPill label="Factures" value={n} color={T.ink700} />
            <StatPill label={referenceLabel} value={referenceValue} color={T.info} />
            {/* Budget/projection are not carried by a commande series (they live in the
                Budget tab), so show them only for factures as σ / CV. */}
            <StatPill label="Écart-type σ" value={`€${sigma.toLocaleString("fr-FR", { minimumFractionDigits: 0 })}`} color={T.ink700} />
            <StatPill label="CV" value={`${(cv * 100).toFixed(1)}%`} color={cv > 0.25 ? T.red : T.ink700} />
            <StatPill label={thresholdLabel} value={thresholdValue} color={thresholdColor} />
            <StatPill label={minLabel} value={`€${Math.round(minThreshold).toLocaleString("fr-FR")}`} color={T.success} />
            <StatPill label={maxLabel} value={`€${Math.round(maxThreshold).toLocaleString("fr-FR")}`} color={T.red} />
            {isSeasonal && <StatPill label="Mode" value="Saisonnier" color={T.warning} />}
          </div>

          <div className={styles.configCard}>
            <div className={styles.configHeader}>
              <div>
                <div className={styles.configTitle}>
                  {series.name || series.id}
                </div>
                <div className={styles.configMeta}>
                  {isCommand
                    ? `${n} cmd. · total €${(series.totalCommandes ?? 0).toLocaleString("fr-FR", { minimumFractionDigits: 0 })} · projection €${(series.projection ?? 0).toLocaleString("fr-FR", { minimumFractionDigits: 0 })}`
                    : `${n} fact. · μ €${mu.toLocaleString("fr-FR", { minimumFractionDigits: 0 })} · CV ${(cv * 100).toFixed(1)}%`}
                </div>
              </div>
              <span className={cx(styles.activeBadge, stateMeta.tone === "muted" ? styles.badgeInactive : styles.badgeActive)}>
                {stateMeta.label}
              </span>
            </div>

            <div className={styles.configBody}>
              <div className={styles.toleranceBox}>
                <div className={styles.blockTitle}>
                  Tolérances
                </div>
                {[
                  ["Montant (%)", tolerancePct, `±${tolerancePct}%`, false],
                  ["Date (jours)", toleranceDays, `±${toleranceDays}j`, true],
                ].map(([label, value, display, isDate]) => (
                  <div key={label} className={styles.toleranceRow}>
                    <span className={styles.toleranceLabel}>{label}</span>
                    <input type="range" min={isDate ? 1 : 0} max={isDate ? 60 : 50}
                      value={value} disabled
                      className={styles.toleranceRange} />
                    <span className={styles.toleranceValue}>
                      {display}
                    </span>
                  </div>
                ))}
                <div className={styles.thresholdGrid}>
                  {[
                    { label: "Seuil max", val: `€${Math.round(maxBound).toLocaleString("fr-FR")}`, tone: "red" },
                    { label: "Seuil min", val: `€${Math.round(minBound).toLocaleString("fr-FR")}`, tone: "success" },
                  ].map(d => (
                    <div key={d.label} className={cx(styles.thresholdCard, d.tone === "red" ? styles.thresholdRed : styles.thresholdSuccess)}>
                      {d.label}: <strong className={cx(styles.thresholdValue, d.tone === "red" ? styles.textRed : styles.textSuccess)}>{d.val}</strong>
                    </div>
                  ))}
                </div>
              </div>

              <div className={styles.noteBox}>
                <div className={styles.noteTitle}>
                  Saisonnalité & prévision automatiques
                </div>
                <div className={styles.noteText}>
                  Le moteur détecte automatiquement la saisonnalité, le rythme de facturation et la fenêtre de prévision. Seules les tolérances restent configurables.
                </div>
              </div>
            </div>
          </div>

          <div className={styles.card}>
            <SectionTitle icon={<TrendingUp size={13} />}>Montants dans le temps</SectionTitle>
            <ResponsiveContainer width="100%" height={185}>
              <LineChart data={timeSeriesData} margin={{ top: 5, right: 10, bottom: 0, left: 0 }}>
                <CartesianGrid strokeDasharray="3 3" stroke="#F0EEE8" />
                <XAxis dataKey="date" tick={{ fontSize: 10, fill: T.ink400, fontFamily: T.mono }} />
                <YAxis tick={{ fontSize: 10, fill: T.ink400 }} tickFormatter={v => `€${v.toLocaleString("fr-FR")}`} />
                <Tooltip
                  formatter={v => [`€${Number(v).toFixed(2)}`, "Montant"]}
                />
                <ReferenceLine y={mu} stroke={T.red} strokeDasharray="5 5" strokeWidth={1.5}
                  label={{ value: "μ", position: "right", fontSize: 10, fill: T.red }} />
                <Line type="monotone" dataKey="amt" stroke={T.info} strokeWidth={2} dot={false} />
              </LineChart>
            </ResponsiveContainer>
          </div>

          <SeriesSeasonalitySection monthlyData={monthlyData} mu={mu} />

          <div className={styles.card}>
            <SectionTitle icon={<Clock size={13} />}>Écarts entre factures</SectionTitle>
            <div className={styles.rhythmSummary}>
              <div>
                <div className={styles.rhythmNumber}>
                  {medianGap}<span className={styles.rhythmUnit}>j</span>
                </div>
                <div className={styles.rhythmLabel}>
                  Écart médian
                </div>
              </div>
              <div className={styles.rhythmDivider} />
              <div>
                <div className={styles.rhythmName}>
                  {detectedRhythm}
                </div>
                <div className={styles.rhythmLabel}>
                  Rythme détecté
                </div>
              </div>
            </div>
            <ResponsiveContainer width="100%" height={130}>
              <BarChart data={rhythmData} margin={{ top: 5, right: 8, bottom: 0, left: 0 }}>
                <CartesianGrid strokeDasharray="3 3" stroke="#F0EEE8" vertical={false} />
                <XAxis dataKey="idx" tick={{ fontSize: 9, fill: T.ink400, fontFamily: T.mono }} interval={2} />
                <YAxis tick={{ fontSize: 10, fill: T.ink400 }} domain={[0, Math.max(36, Math.ceil(medianGap * 1.25))]} />
                <Tooltip
                  formatter={v => [`${v} jours`, "Écart"]}
                />
                <ReferenceLine y={medianGap} stroke={T.warning} strokeDasharray="4 4" strokeWidth={1.5} />
                <Bar dataKey="gap" fill={T.ink300} radius={[3, 3, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </div>

          <SeriesForecastGrid
            expectedInvoiceDays={expectedInvoiceDays}
            monthlyMuMap={monthlyMuMap}
            mu={mu}
            tolerancePct={tolerancePct}
            toleranceDays={toleranceDays}
          />

        </div>
      </dialog>
    </div>
  );

  return createPortal(drawer, document.body);
}

