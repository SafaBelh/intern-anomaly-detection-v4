import { RefreshCw, Scale, TrendingUp } from "lucide-react";
import { BUDGET_COLORS, KIND_META, TARGETS, clearBudgetAnalysisCache } from "./ErpAnalysisModel";
import { Panel } from "./ErpAnalysisPrimitives";
import styles from "./ErpAnalysisTabs.module.css";

export function ErpAnalysisHeader({ tab, result, state, targetMode, setTargetMode, customDate, setCustomDate, setRefresh }) {
  const needsSelection = result?.status === "needs_selection";
  const configured = result && result.configured !== false;
  const failedConnectors = (result?.connectors || []).filter(connector => connector.status !== "ok");
  const allWarnings = [
    ...(result?.warnings || []),
    ...(result?.connectors || []).flatMap(connector => (connector.warnings || []).map(warning => `${connector.connectorName} : ${warning}`)),
  ];
  let TabIcon = KIND_META[tab]?.Icon;
  if (tab === "synthese") TabIcon = Scale;
  else if (tab === "previsions") TabIcon = TrendingUp;
  const tabTitle = KIND_META[tab]?.title || (tab === "synthese" ? "Synthèse globale" : "Prévisions");

  return (
    <Panel>
      <div className={styles.headerRow}>
        <div className={styles.headerIcon}><TabIcon size={15} color={BUDGET_COLORS.info} /></div>
        <div className={styles.headerText}>
          <div className={styles.headerTitle}>Budget intelligence · {tabTitle}</div>
          <div className={styles.headerSubtitle}>Exercice {result?.connectors?.find(connector => connector.fiscalYear)?.fiscalYear || ""} · analyse par pointeur budgétaire (axes du connecteur)</div>
        </div>
        {TARGETS.map(mode => (
          <button key={mode.id} type="button" onClick={() => setTargetMode(mode.id)} className={`${styles.targetButton} ${targetMode === mode.id ? styles.targetButtonActive : ""}`}>{mode.label}</button>
        ))}
        {targetMode === "CUSTOM" && <input type="date" value={customDate} onChange={event => setCustomDate(event.target.value)} className={styles.dateInput} />}
        <button type="button" title="Actualiser" onClick={() => { clearBudgetAnalysisCache(); setRefresh(refresh => refresh + 1); }} className={styles.refreshButton}><RefreshCw size={12} /></button>
      </div>
      {state?.loading && <div className={styles.statusMessage}>Chargement de l'analyse budgétaire…</div>}
      {state?.error && <div className={`${styles.statusMessage} ${styles.errorMessage}`}>{state.error}</div>}
      {!state?.loading && !state?.error && result && !configured && !needsSelection && (
        <div className={styles.statusMessage}>Aucune configuration budget ERP — configurez le « Détail Budget » du connecteur dans Intégrations pour activer ces analyses.</div>
      )}
      {needsSelection && <div className={`${styles.statusMessage} ${styles.warningMessage}`}>{result.message || "Plusieurs connecteurs budget — choisissez-en un dans le sélecteur ci-dessus."}</div>}
      {failedConnectors.length > 0 && <div className={styles.connectorErrors}>{failedConnectors.map((connector) => <div key={connector.connectorName}>{connector.connectorName} : {connector.message || "analyse impossible"}</div>)}</div>}
      {allWarnings.length > 0 && (
        <details className={styles.warningList}>
          <summary className={styles.warningSummary}>
            ⚠ {allWarnings.length} avertissement(s) — consommation sans ligne budgétaire correspondante · afficher le détail
          </summary>
          <div className={styles.warningDetail}>
            {allWarnings.map((warning) => <div key={warning}>⚠ {warning}</div>)}
          </div>
        </details>
      )}
    </Panel>
  );
}
