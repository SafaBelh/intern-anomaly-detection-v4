import { SlidersHorizontal } from "lucide-react";
import { COLORS } from "@/constants/colors";
import { normalizePipelineRecordType } from "@/constants/integrationWizard";
import { updatePipeline } from "@/features/pipelines/api/pipelinesApi";
import { updatePipelineStore } from "@/features/pipelines/model/pipelineActions";
import { Icon } from "@/shared/ui/Icon";
import styles from "../../pages/PipelinesView.module.css";

export function PipelineCard({ pipeline, toast, setAuditPipeline, setMlPipeline, setConfigPipeline, setDeepConfigPipeline }) {
  const isPaused = pipeline.status === "paused";
  const isError = pipeline.status === "warning";
  const isFailed = pipeline.status === "failed";
  // CURRENT anomaly count/rate from the backend pipeline DTO (no client
  // aggregation over the invoice store). Describes the present state.
  const anomalyCount = pipeline.currentAnomalyCount ?? 0;
  const anomalyRate = (pipeline.anomalyRate ?? 0) * 100;
  const tolerancePct = pipeline.tolerancePct ?? pipeline.config?.tolerancePct ?? 15;
  const toleranceDays = pipeline.toleranceDays ?? pipeline.config?.toleranceDays ?? 10;
  // recordType is authoritative; kind/templateKey remains the legacy fallback.
  const explicitRecordType = pipeline.config?.recordType || pipeline.recordType;
  const kindStr = String(pipeline.kind || pipeline.templateKey || "").toUpperCase();
  const isCommande = explicitRecordType
    ? normalizePipelineRecordType(explicitRecordType, null, "INVOICE") === "COMMANDE"
    : kindStr.includes("COMMANDE") || kindStr.includes("CMD");
  const unitLabel = isCommande ? "Commandes" : "Factures";
  let statusColor = COLORS.grey400;
  let statusLabel = "En pause";
  let statusIcon = "pauseCircle";
  let statusDotClass = styles.statusDotPaused;
  let statusBadgeClass = styles.statusBadgePaused;
  if (pipeline.status === "actif") {
    statusColor = COLORS.success;
    statusLabel = "Actif";
    statusIcon = "check";
    statusDotClass = styles.statusDotActive;
    statusBadgeClass = styles.statusBadgeActive;
  } else if (isFailed) {
    statusColor = COLORS.red;
    statusLabel = "Échec d'activation";
    statusIcon = "triangle";
    statusDotClass = styles.statusDotFailed;
    statusBadgeClass = styles.statusBadgeFailed;
  } else if (isError) {
    statusColor = COLORS.warning;
    statusLabel = "Alerte";
    statusIcon = "triangle";
    statusDotClass = styles.statusDotWarning;
    statusBadgeClass = styles.statusBadgeWarning;
  }

  return (
    <div
      key={pipeline.id}
      className={`glass-card ${styles.pipelineCard}`}
    >
      <div className={styles.cardHeader}>
        <div className={styles.cardTitleBlock}>
          <div className={styles.cardTitle}>{pipeline.name}</div>
          <div className={styles.cardMeta}>
            <span className={`${styles.statusDot} ${statusDotClass}`} />
            {pipeline.connector} · {pipeline.freq}
          </div>
        </div>
        <span className={`${styles.statusBadge} ${statusBadgeClass}`}>
          <Icon name={statusIcon} size={11} color={statusColor} />
          {statusLabel}
        </span>
      </div>
      {pipeline.description && <p className={styles.description}>{pipeline.description}</p>}
      {isFailed && pipeline.activationError && (
        <div className={styles.activationError}>Échec d'activation : {pipeline.activationError}</div>
      )}
      {/* Standalone custom pipelines (no connector) are not part of any
          ERP budget context until explicitly mapped. */}
      {!pipeline.connectorId && (
        <div
          className={styles.unmappedNotice}
          title="Ce pipeline n'est pas rattaché à un connecteur ERP : il alimente les séries et anomalies, mais pas le budget ERP tant qu'il n'est pas mappé à un contexte budget."
        >
          <span>Non liée à un contexte budget</span>
          <button
            onClick={(event) => {
              event.stopPropagation();
              toast(
                "Pour inclure ce pipeline au budget, mappez-le à un connecteur dans Intégrations → Budget.",
                "info",
              );
            }}
            className={styles.mapBudgetButton}
          >
            Mapper au budget →
          </button>
        </div>
      )}
      {/* (Removed the client-computed 12-month sparkline — anomaly analytics
          are backend-only; the current-rate KPI below comes from the API.) */}
      <div className={styles.kpiGrid}>
        {[
          {
            lbl: unitLabel,
            val: pipeline.invoicesProcessed.toLocaleString("fr-FR"),
            sub: null,
            cardClass: styles.kpiCardNeutral,
            valueClass: styles.kpiValueNeutral,
          },
          {
            lbl: "Taux anomalies",
            val: `${anomalyRate.toFixed(1)}%`,
            sub: `${anomalyCount} détectées`,
            cardClass: styles.kpiCardWarning,
            valueClass: anomalyRate > 3 ? styles.kpiValueDanger : styles.kpiValueWarning,
          },
          {
            lbl: "Tolérance",
            rows: [`(±) ${tolerancePct}% Montant`, `(±) ${toleranceDays} Jours`],
            cardClass: styles.kpiCardInfo,
            valueClass: styles.kpiValueInfo,
          },
        ].map((k) => (
          <div key={k.lbl} className={`${styles.kpiCard} ${k.cardClass}`}>
            <div className={styles.kpiLabel}>{k.lbl}</div>
            {k.rows ? (
              <div className={styles.kpiRows}>
                {k.rows.map((row) => (
                  <div key={row} className={`${styles.kpiRowValue} ${k.valueClass}`}>
                    {row}
                  </div>
                ))}
              </div>
            ) : (
              <div className={`${styles.kpiValue} ${k.valueClass}`}>{k.val}</div>
            )}
            {!k.rows && k.sub && <div className={styles.kpiSub}>{k.sub}</div>}
          </div>
        ))}
      </div>
      <div className={styles.cardFooter}>
        <span className={styles.lastRun}>
          Dernier run :{" "}
          {pipeline.lastRun
            ? new Date(pipeline.lastRun).toLocaleString("fr-FR", {
                day: "2-digit",
                month: "2-digit",
                hour: "2-digit",
                minute: "2-digit",
              })
            : "Jamais exécuté"}
        </span>
        <div className={styles.actionGroup}>
          <button
            onClick={(event) => {
              event.stopPropagation();
              setAuditPipeline(pipeline);
            }}
            className="btn-icon"
            title="Audit du dernier run"
          >
            <Icon name="fileText" size={15} color={COLORS.grey600} />
          </button>
          <button
            onClick={(event) => {
              event.stopPropagation();
              setMlPipeline(pipeline);
            }}
            className="btn-icon"
            title="Analyse ML"
          >
            <Icon name="sparkle" size={15} color={COLORS.grey600} />
          </button>
          {/* Deep (structural) config — STANDALONE pipelines only. Connector-inherited
              pipelines are configured on the connector, shared across its tenants. */}
          {!pipeline.connectorId && setDeepConfigPipeline && (
            <button
              onClick={(event) => {
                event.stopPropagation();
                setDeepConfigPipeline(pipeline);
              }}
              className="btn-icon"
              title="Configuration avancée (source, requête, regroupement)"
            >
              <SlidersHorizontal size={15} color={COLORS.grey600} />
            </button>
          )}
          <button
            onClick={(event) => {
              event.stopPropagation();
              setConfigPipeline(pipeline);
            }}
            className="btn-icon"
            title="Configurer (nom, planification, tolérances)"
          >
            <Icon name="gear" size={15} color={COLORS.grey600} />
          </button>
          <button
            onClick={async (event) => {
              event.stopPropagation();
              try {
                // Persisted: the backend also (un)arms the schedule.
                await updatePipeline(pipeline.id, {
                  status: isPaused ? "ACTIVE" : "DRAFT",
                  adminTenantId: pipeline.tenantId,
                });
                updatePipelineStore(pipeline.id, {
                  status: isPaused ? "actif" : "paused",
                });
                toast(isPaused ? "Pipeline démarré" : "Pipeline mis en pause", "info");
              } catch (err) {
                toast(err.message || "Changement de statut impossible", "error");
              }
            }}
            className={`${styles.scheduleToggle} ${isPaused ? styles.scheduleTogglePaused : styles.scheduleToggleActive}`}
            title={isPaused ? "Démarrer" : "Mettre en pause"}
          >
            <Icon name={isPaused ? "play" : "pauseCircle"} size={13} color="currentColor" />
            <span>{isPaused ? "Démarrer" : "Pause"}</span>
          </button>
          {/* Delete is intentionally NOT on the card — it lives in the pipeline
              params/config (setConfigPipeline) to avoid accidental deletion. */}
        </div>
      </div>
    </div>
  );
}
