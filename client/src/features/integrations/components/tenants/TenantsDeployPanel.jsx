import { AlertTriangle, BrainCircuit, Check, RefreshCw, Zap } from "lucide-react";
import { INTEGRATION_COLORS } from "@/features/integrations/utils/theme";
import { cx } from "./tenantsStepClassNames";
import styles from "./TenantsStep.module.css";

function deployRowStatusClass(jobStatus) {
  if (jobStatus === "SUCCESS") return styles.rowSuccess;
  if (jobStatus === "FAILED") return styles.rowFailed;
  if (jobStatus === "PARTIAL_SUCCESS") return styles.rowPartial;
  if (jobStatus === "RUNNING") return styles.rowRunning;
  return styles.rowIdle;
}

export function TenantsDeployPanel({ activeLinkedTenants, data, deployAll, deployPolling, deployState, enabledTemplatesCount, hasAdapterPipelines, onPersist, savingConnector, setProfiler, setSavingConnector, toast }) {
  return (
    <div className={cx(styles.deployPanel, data.id ? styles.deployPanelReady : styles.deployPanelPending)}>
      <div className={styles.deployHeader}>
        <div className={cx(styles.deployIcon, data.id ? styles.deployIconReady : styles.deployIconPending)}>
          <Zap size={15} color={data.id ? INTEGRATION_COLORS.success : INTEGRATION_COLORS.warning} />
        </div>
        <div className={styles.deployText}>
          <div className={styles.deployTitle}>Déploiement des pipelines</div>
          <div className={styles.deployMeta}>
            {activeLinkedTenants.length} tenant(s) actif(s) et lié(s) · {enabledTemplatesCount} pipeline(s) par tenant
            {activeLinkedTenants.length > 0 && ` · durée estimée ≈ ${Math.max(1, Math.round(activeLinkedTenants.length * enabledTemplatesCount * 50 / 3 / 60))} min (3 activations en parallèle)`}
          </div>
          {hasAdapterPipelines && (
            <button type="button" className={styles.profilerButtonGlobal} onClick={() => setProfiler({ tenant: null })} title="Analyse avancée : évaluer tous les regroupements sur l'ensemble des données du connecteur">
              <BrainCircuit size={12} /> Analyse avancée du regroupement (avant déploiement)
            </button>
          )}
        </div>
        {data.id ? (
          <button type="button" className={cx("btn btn-primary", activeLinkedTenants.length === 0 && styles.dimmed)} disabled={activeLinkedTenants.length === 0 || deployPolling} onClick={deployAll}>
            {deployPolling ? <RefreshCw size={13} className="spin" /> : <Zap size={13} />} Déployer vers {activeLinkedTenants.length} tenant(s)
          </button>
        ) : (
          <button type="button" className="btn btn-primary" disabled={savingConnector} onClick={async () => {
            setSavingConnector(true);
            try { await onPersist?.(); } catch (error) { toast(error.message || "Sauvegarde impossible", "error"); }
            finally { setSavingConnector(false); }
          }}>
            {savingConnector ? <RefreshCw size={13} className="spin" /> : <Check size={13} />} Sauvegarder le connecteur
          </button>
        )}
      </div>
      {!data.id && <div className={styles.deployHelp}>Les pipelines sont créés côté serveur à partir des templates <strong>sauvegardés</strong> — sauvegardez d'abord (le wizard reste ouvert), puis déployez.</div>}
      {deployState?.phase === "error" && <div className={styles.deployError}>{deployState.error}</div>}
      {deployState?.phase === "invalid" && (
        <div className={styles.invalidPanel}>
          <div className={styles.invalidHeader}>
            <AlertTriangle size={15} color={INTEGRATION_COLORS.red} />
            <span className={styles.invalidTitle}>Déploiement bloqué — pipelines invalides</span>
          </div>
          {(deployState.errors || []).map((error) => (
            <div key={`${error.templateKey}-${error.message}`} className={styles.invalidRow}>
              <span className={styles.invalidTemplate}>{error.templateKey}</span>
              <span className={styles.invalidMessage}> — {error.message}</span>
            </div>
          ))}
          <div className={styles.invalidHelp}>Corrigez les mappages de colonnes dans l'étape Pipelines, sauvegardez, puis redéployez.</div>
        </div>
      )}
      {deployState?.totals && (() => {
        const totals = deployState.totals;
        const done = (totals.success || 0) + (totals.failed || 0) + (totals.partial || 0);
        const total = Math.max(1, (totals.running || 0) + (totals.pending || 0) + done);
        return (
          <div className={styles.progressBlock}>
            <div className={styles.progressMeta}>
              <span>{deployState.phase === "done" ? "Déploiement terminé" : "Déploiement en cours…"}</span>
              <span>{done}/{total} terminé(s) · {totals.running || 0} en cours · {totals.pending || 0} en attente{(totals.failed || 0) > 0 ? ` · ${totals.failed} échec(s)` : ""}</span>
            </div>
            <progress className={cx(styles.progressBar, (totals.failed || 0) > 0 && styles.progressBarWarning)} value={done} max={total} />
            <div className={styles.deployRows}>
              {(deployState.rows || []).map((row) => {
                const statusClass = deployRowStatusClass(row.jobStatus);
                return (
                  <span key={row.connectionId} className={cx("mono", styles.deployRow, statusClass)}>
                    {row.externalId} · {row.jobStatus === "RUNNING" ? `${row.pipelinesCompleted ?? 0}/${row.pipelinesTotal ?? "?"} pipelines` : (row.jobStatus || "non démarré")}
                  </span>
                );
              })}
            </div>
          </div>
        );
      })()}
    </div>
  );
}
