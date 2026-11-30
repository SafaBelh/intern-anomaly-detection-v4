import { createPortal } from "react-dom";
import { Bell, BellOff, Check, X as LucideX } from "lucide-react";
import { COLORS } from "@/constants/colors";
import { useToast } from "@/contexts/toastContextValue";
import { selectAlertsForTenant } from "@/features/alerts/model/alertSelectors";
import { markAlertRead } from "@/features/alerts/model/alertActions";
import { useSession } from "@/features/auth/model/useSession";
import { selectPipelinesForTenant } from "@/features/pipelines/model/pipelineSelectors";
import { useAppSelector } from "@/store/hooks";
import { formatAlertMessage, formatGroupDimensionLabel, normalizeSeverity } from "@/utils/formatters";
import styles from "./NotifDrawer.module.css";

const cleanLabel = (value) => {
  const text = String(value ?? "").replaceAll("Â·", "·").trim();
  if (!text || text === "—" || text.toLowerCase() === "null" || text.toLowerCase() === "undefined") return "";
  return text;
};

const firstLabel = (...values) => values.map(cleanLabel).find(Boolean) || "";

const compactIdLabel = (prefix, value) => {
  const text = cleanLabel(value);
  if (!text) return "";
  return `${prefix} ${text}`;
};

const detailItemsForAlert = (alert, pipelines) => {
  const pipeline = pipelines.find((item) => item.id === alert.pipelineId);
  const pipelineLabel = firstLabel(alert.pipelineName, pipeline?.name, compactIdLabel("Pipeline", alert.pipelineId));
  const seriesComposite = [
    firstLabel(alert.seriesSupplier, alert.supplier, alert.supplierName, alert.invoiceSupplier),
    firstLabel(alert.seriesLabel, alert.label),
  ].filter(Boolean).join(" · ");
  const seriesRaw = firstLabel(
    alert.seriesName,
    seriesComposite,
    alert.groupKey,
    alert.groupLabel,
    compactIdLabel("Série", alert.seriesId || alert.series_id),
  );
  const seriesLabel = seriesRaw ? formatGroupDimensionLabel(seriesRaw) : "";

  return [
    { label: "Pipeline", value: pipelineLabel },
    { label: "Série", value: seriesLabel },
  ].filter((item) => item.value);
};

export function NotifDrawer({ open, onClose, onNavigate }) {
  const { tenant } = useSession();
  const toast = useToast();
  const tenantAlerts = useAppSelector((state) => selectAlertsForTenant(state, tenant?.id));
  const pipelines = useAppSelector((state) => selectPipelinesForTenant(state, tenant?.id));
  if (!tenant) return null;
  const alerts = tenantAlerts.slice().sort((a, b) => +new Date(b.timestamp || 0) - +new Date(a.timestamp || 0));
  const unread = alerts.filter(a => !a.read);

  return createPortal(
    <>
      {open && (
        <div className={styles.portal}>
          <button
            type="button"
            className={styles.backdrop}
            aria-label="Fermer"
            onClick={onClose}
          />
          <div
            className={`scale-in ${styles.drawer}`}
          >
            <div className={styles.header}>
              <div className={styles.headerMain}>
                <div className={styles.headerIcon}>
                  <Bell size={16} color={COLORS.red} />
                </div>
                <div>
                  <div className={styles.title}>Notifications</div>
                  <div className={styles.subtitle}>{unread.length} non lue{unread.length === 1 ? "" : "s"}</div>
                </div>
              </div>
              <div className={styles.headerActions}>
                {unread.length > 0 && (
                  <button
                    className={`btn-ghost ${styles.readAllBtn}`}
                    onClick={() => { unread.forEach(a => markAlertRead(a.id)); toast("Toutes les alertes marquées comme lues", "success"); }}
                  >
                    Tout lire
                  </button>
                )}
                <button className="btn-icon" onClick={onClose}><LucideX size={14} color={COLORS.grey500} /></button>
              </div>
            </div>
            <div className={styles.list}>
              {alerts.length === 0 ? (
                <div className={styles.empty}>
                  <div className={styles.emptyIcon}>
                    <BellOff size={26} color={COLORS.red} strokeWidth={1.8} />
                  </div>
                  <div className={styles.emptyTitle}>Aucune alerte</div>
                  <div className={styles.emptySubtitle}>Vous êtes à jour !</div>
                </div>
              ) : alerts.map(a => {
                const severity = normalizeSeverity(a.severity);
                const severityClass = {
                  critical: styles.severityCritical,
                  warning: styles.severityWarning,
                  info: styles.severityInfo,
                }[severity] || styles.severityDefault;
                const details = detailItemsForAlert(a, pipelines);
                return (
                  <div
                    key={a.id}
                    className={`${styles.alertRow} ${a.read ? styles.read : styles.unread} ${severityClass}`}
                  >
                    <div className={styles.dot} />
                    <div className={styles.itemMain}>
                      <div className={styles.message}>{formatAlertMessage(a.message)}</div>
                      {a.timestamp && (
                        <div className={styles.timestamp}>
                          {new Date(a.timestamp).toLocaleString("fr-FR", { day: "2-digit", month: "2-digit", hour: "2-digit", minute: "2-digit" })}
                        </div>
                      )}
                      {details.length > 0 && (
                        <div className={styles.detailChips}>
                          {details.map((item) => (
                            <span key={`${item.label}-${item.value}`} className={styles.detailChip} title={`${item.label} : ${item.value}`}>
                              <strong>{item.label}</strong>
                              <span className={styles.detailValue}>{item.value}</span>
                            </span>
                          ))}
                        </div>
                      )}
                    </div>
                    {!a.read && (
                      <button
                        className={`btn-icon ${styles.markBtn}`}
                        onClick={() => markAlertRead(a.id)}
                        title="Marquer comme lu"
                      >
                        <Check size={12} color={COLORS.grey500} />
                      </button>
                    )}
                  </div>
                );
              })}
            </div>
            <div className={styles.footer}>
              <button
                className={`btn-primary ${styles.viewAllBtn}`}
                onClick={() => { onNavigate("alerts"); onClose(); }}
              >
                Voir toutes les alertes
              </button>
            </div>
          </div>
        </div>
      )}
    </>,
    document.body
  );
}
