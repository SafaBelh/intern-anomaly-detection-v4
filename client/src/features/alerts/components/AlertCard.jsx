import { Check, Clock } from "lucide-react";
import { Icon } from "@/shared/ui/Icon";
import { severityColor } from "@/utils/formatters";
import {
  alertSeverityLabel,
  alertStatusMeta,
  alertTypeMeta,
  parseAmountAlert,
  setCssVars,
} from "./alertViewUtils";
import styles from "../pages/AlertsView.module.css";

export function AlertCard({ alert, tenantName, pipelineName, onConfirm, onFalse, onIgnore, onMarkRead }) {
  const color = severityColor(alert.severity);
  const dateValue = alert.timestamp ? new Date(alert.timestamp) : null;
  const time = dateValue && !Number.isNaN(dateValue.getTime())
    ? dateValue.toLocaleString("fr-FR", {
        day: "2-digit",
        month: "2-digit",
        hour: "2-digit",
        minute: "2-digit",
      })
    : "Date non disponible";
  const sm = alertStatusMeta(alert.status);
  const tm = alertTypeMeta(alert.type);
  const amountAlert = parseAmountAlert(alert.message);
  const showFeedback = alert.status === "en_attente" && !alert.read;
  let iconName = "triangle";
  if (alert.type === "pipeline") iconName = "pipelines";
  else if (alert.severity === "info") iconName = "alerts";

  return (
    <article
      className={`${styles.alertCard} ${alert.read ? styles.alertCardRead : ""}`}
      ref={setCssVars({
        "--card-opacity": alert.read ? 0.78 : 1,
        "--sev-color": color,
        "--sev-bg": `${color}12`,
        "--sev-line": `${color}38`,
      })}
    >
      <div className={styles.iconBox}>
        <Icon
          name={iconName}
          size={18}
          color="currentColor"
        />
      </div>

      <div className={styles.alertContent}>
        {amountAlert ? (
          <>
            <p className={styles.headline}>
              Montant <span className={styles.amount}>{amountAlert.amount} €</span> {amountAlert.relation} au seuil <span className={styles.refAmount}>{amountAlert.threshold} €</span>
            </p>
            <p className={styles.subline}>
              Normal attendu <span>{amountAlert.normal} €</span> · tolérance <span>{amountAlert.tolerance} %</span>
            </p>
            <div
              className={styles.gauge}
              ref={setCssVars({
                "--marker-left": `${amountAlert.markerPct}%`,
                "--threshold-left": `${amountAlert.thresholdPct}%`,
                "--normal-left": `${amountAlert.normalPct}%`,
                "--zone-left": `${amountAlert.zoneStart}%`,
                "--zone-right": `${100 - amountAlert.zoneEnd}%`,
              })}
            >
              <div className={styles.gaugeTrack}>
                <span className={styles.gaugeZone} />
                <span className={styles.gaugeThreshold} />
                <span className={styles.gaugeNormal} />
                <span className={styles.gaugeMarker} />
              </div>
              <div className={styles.gaugeLabels}>
                <span>0 €</span>
                <span className={styles.gaugeFlag}>seuil {amountAlert.threshold} €</span>
                <span>normal {amountAlert.normal} €</span>
              </div>
            </div>
          </>
        ) : (
          <p className={styles.headline}>{alert.message}</p>
        )}

        <div className={styles.metaRow}>
          <span className={styles.timeMeta}>
            <Clock size={12} color="currentColor" className={styles.clockIcon} />
            <span>{time}</span>
          </span>
          <span className={styles.chip}>{tenantName}</span>
          {pipelineName && <span className={styles.chip}>{pipelineName}</span>}
          {alert.seriesName && <span className={styles.chip} title="Série concernée">Série : {alert.seriesName}</span>}
          {alert.invoiceRef && <span className={styles.chip}>#{alert.invoiceRef}</span>}
        </div>

        {showFeedback && alert.type !== "budget_overrun" && (
          <div className={styles.feedbackActions}>
            <button onClick={() => onConfirm(alert)} className={`${styles.feedbackBtn} ${styles.feedbackBtnConfirm}`}>
              <Check size={11} /> Confirmer anomalie
            </button>
            <button onClick={() => onFalse(alert)} className={`${styles.feedbackBtn} ${styles.feedbackBtnFalse}`}>
              <Icon name="shield" size={11} color="currentColor" /> Faux positif
            </button>
            <button onClick={() => onIgnore(alert)} className={`${styles.feedbackBtn} ${styles.feedbackBtnMute}`}>
              Ignorer
            </button>
          </div>
        )}
        {showFeedback && alert.type === "budget_overrun" && (
          <div className={styles.feedbackActions}>
            <button onClick={() => onConfirm(alert)} className={`${styles.feedbackBtn} ${styles.feedbackBtnConfirm}`}>
              <Check size={11} /> Confirmer dépassement
            </button>
            <button onClick={() => onIgnore(alert)} className={`${styles.feedbackBtn} ${styles.feedbackBtnMute}`}>
              Ignorer
            </button>
          </div>
        )}
      </div>

      <div className={styles.cardActions}>
        <div className={styles.tagRow}>
          <span
            className={styles.tag}
            ref={setCssVars({
              "--tag-bg": `${tm.color}14`,
              "--tag-color": tm.color,
              "--tag-border": `${tm.color}24`,
            })}
          >
            {tm.label}
          </span>
          <span
            className={styles.tag}
            ref={setCssVars({
              "--tag-bg": alert.severity === "critical" ? color : `${color}18`,
              "--tag-color": alert.severity === "critical" ? "#fff" : color,
              "--tag-border": `${color}28`,
            })}
          >
            {alertSeverityLabel(alert.severity)}
          </span>
          {alert.read && (
            <span
              className={styles.tag}
              ref={setCssVars({
                "--tag-bg": sm.bg,
                "--tag-color": sm.color,
                "--tag-border": `${sm.color}22`,
              })}
            >
              {sm.label}
            </span>
          )}
        </div>
        {alert.read ? (
          <button className={`${styles.markReadBtn} ${styles.markReadDone}`} disabled>
            <Check size={12} /> Lu
          </button>
        ) : (
          <button onClick={() => onMarkRead(alert)} className={styles.markReadBtn}>
            <Check size={12} /> Marquer lu
          </button>
        )}
      </div>
    </article>
  );
}
