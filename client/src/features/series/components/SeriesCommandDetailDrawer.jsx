import { Activity, AlertTriangle, TrendingUp, X } from "lucide-react";
import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import { T } from "@/features/series/utils/seriesHelpers";
import { SectionTitle, StatPill } from "@/features/series/components/seriesComponents";
import styles from "./SeriesDetailModal.module.css";

const cx = (...names) => names.filter(Boolean).join(" ");

export function SeriesCommandDetailDrawer({
  series,
  pipeline,
  onClose,
  n,
  mu,
  commandAlerts,
  commandMonthlyData,
}) {
  return (
    <div className={styles.overlay}>
      <button type="button" className={styles.overlayBackdrop} aria-label="Fermer" onClick={onClose} />
      <dialog open className={styles.drawer}>
        <div className={styles.header}>
          <div className={styles.headerMain}>
            <div className={cx(styles.statusDot, commandAlerts.length ? styles.statusAlert : styles.statusSuccess)} />
            <div>
              <div className={styles.title}>{series.name || series.id}</div>
              <div className={styles.subtitle}>
                <span className={styles.subtitleStrong}>{pipeline?.name}</span>
                <span className={styles.dotSeparator}>·</span>
                <span>Analyse commandes par ligne budgétaire</span>
              </div>
            </div>
          </div>
          <button onClick={onClose} aria-label="Fermer" className={styles.closeButton}>
            <X size={14} color={T.ink500} />
          </button>
        </div>

        <div className={styles.body}>
          <div className={styles.pillStrip}>
            <StatPill label="Commandes YTD" value={n} color={T.ink700} />
            {/* Montant = μ × n (same source as the card). Budget/projection live in the
                Budget tab, not on a commande series, so they are not shown here. */}
            <StatPill
              label="Montant YTD"
              value={`€${(series.totalCommandes ?? mu * n).toLocaleString("fr-FR", { minimumFractionDigits: 0 })}`}
              color={T.info}
            />
            <StatPill
              label="Moyenne"
              value={`€${mu.toLocaleString("fr-FR", { minimumFractionDigits: 0 })}`}
              color={T.warning}
            />
            <StatPill
              label="Alertes"
              value={commandAlerts.length}
              color={commandAlerts.length ? T.red : T.success}
            />
          </div>

          <div className={styles.card}>
            <SectionTitle icon={<Activity size={13} />}>Comportement mensuel des commandes</SectionTitle>
            <div className={styles.commandChartBox}>
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={commandMonthlyData} margin={{ top: 5, right: 10, bottom: 0, left: 0 }}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#F0EEE8" />
                  <XAxis dataKey="month" tick={{ fontSize: 10, fill: T.ink400 }} />
                  <YAxis tick={{ fontSize: 10, fill: T.ink400 }} allowDecimals={false} />
                  <Tooltip />
                  <Bar dataKey="histCount" name="Cmd hist. moyenne" fill={T.ink300} radius={[4, 4, 0, 0]} minPointSize={3} />
                  <Bar dataKey="currentCount" name="Cmd 2026" fill={T.info} radius={[4, 4, 0, 0]} minPointSize={3} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          </div>

          <div className={styles.card}>
            <SectionTitle icon={<TrendingUp size={13} />}>Montants mensuels</SectionTitle>
            <div className={styles.commandChartBox}>
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={commandMonthlyData} margin={{ top: 5, right: 10, bottom: 0, left: 0 }}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#F0EEE8" />
                  <XAxis dataKey="month" tick={{ fontSize: 10, fill: T.ink400 }} />
                  <YAxis tick={{ fontSize: 10, fill: T.ink400 }} tickFormatter={(v) => `€${v.toLocaleString("fr-FR")}`} />
                  <Tooltip formatter={(v) => [`€${Number(v).toFixed(2)}`, "Montant"]} />
                  <Bar dataKey="histAmount" name="Montant hist. moyen" fill={T.ink300} radius={[4, 4, 0, 0]} minPointSize={3} />
                  <Bar dataKey="currentAmount" name="Montant 2026" fill={T.warning} radius={[4, 4, 0, 0]} minPointSize={3} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          </div>

          <div className={styles.card}>
            <SectionTitle icon={<AlertTriangle size={13} />}>Règles d'alerte</SectionTitle>
            {commandAlerts.length === 0 ? (
              <div className={styles.alertEmpty}>Aucun mois ne dépasse les seuils de volume ou de montant pour cette série.</div>
            ) : (
              <div className={styles.alertList}>
                {commandAlerts.map((m) => (
                  <div key={m.month} className={styles.alertItem}>
                    <strong className={styles.alertMonth}>{m.month}</strong> · {m.countAlert ? `volume x${m.countRatio.toFixed(1)} ` : ""}{m.amountAlert ? `montant x${m.amountRatio.toFixed(1)}` : ""}
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      </dialog>
    </div>
  );
}
