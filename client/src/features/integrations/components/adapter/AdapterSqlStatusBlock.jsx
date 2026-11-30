import { useMemo } from "react";
import { AlertTriangle, Loader2, RefreshCw } from "lucide-react";
import { cx } from "./adapterSqlWorkbenchUtils";
import styles from "./AdapterSqlWorkbench.module.css";

export function AdapterSqlStatusBlock({ analyzeStatuses, mode, setStatusClass, state, statusError, statusLoading, statusValues }) {
  const statusCounts = useMemo(() => {
    const map = state.statusMap || {};
    return {
      PROVISIONAL: Object.values(map).filter((value) => value === "PROVISIONAL").length,
      FINAL: Object.values(map).filter((value) => value === "FINAL").length,
      REJECTED: Object.values(map).filter((value) => value === "REJECTED").length,
    };
  }, [state.statusMap]);

  if (mode !== "document" || !state.roles?.status) return null;

  return (
    <div className={styles.statusBlock}>
      <div className={styles.blockHeader}>
        <span className={styles.blockTitle}>
          Statuts de <span className="mono">{state.roles.status}</span> — classez chaque valeur
        </span>
        <button type="button" className={cx("btn", styles.analyzeButton)} onClick={analyzeStatuses} disabled={statusLoading || !state.adapterSql?.trim()}>
          {statusLoading ? <Loader2 size={12} className={styles.spin} /> : <RefreshCw size={12} />}
          Analyser les valeurs réelles
        </button>
      </div>
      {statusError && (
        <div className={styles.errorBox}>
          <AlertTriangle size={13} />
          <pre className={styles.errorText}>{statusError}</pre>
        </div>
      )}
      {(statusValues || Object.keys(state.statusMap || {}).length > 0) && (
        <>
          <div className={styles.bucketSummary}>
            <span className={cx(styles.bucketPill, styles.bucketProv)}>Provisoire · {statusCounts.PROVISIONAL}</span>
            <span className={cx(styles.bucketPill, styles.bucketFinal)}>Final · {statusCounts.FINAL}</span>
            <span className={cx(styles.bucketPill, styles.bucketRej)}>Rejeté · {statusCounts.REJECTED}</span>
            <span className={styles.bucketHint}>Provisoire = suivi et réconcilié · Final = définitif (consomme le budget) · Rejeté = jamais importé.</span>
          </div>
          <div className={styles.statusList}>
            {(statusValues || Object.keys(state.statusMap || {}).map((value) => ({ value, count: null }))).map((value) => {
              const key = value.value == null ? "" : String(value.value);
              const cls = state.statusMap?.[key] || "PROVISIONAL";
              return (
                <div key={key} className={styles.statusRow}>
                  <span className={cx("mono", styles.statusValue)}>{key === "" ? "∅ (vide)" : key}</span>
                  {value.count != null && <span className={styles.statusCount}>{Number(value.count).toLocaleString("fr-FR")} lignes</span>}
                  <div className={styles.segmented}>
                    {[
                      ["PROVISIONAL", "Provisoire", styles.segProv],
                      ["FINAL", "Final", styles.segFinal],
                      ["REJECTED", "Rejeté", styles.segRej],
                    ].map(([id, label, activeClass]) => (
                      <button key={id} type="button" className={cx(styles.segButton, cls === id && activeClass)} onClick={() => setStatusClass(key, id)}>
                        {label}
                      </button>
                    ))}
                  </div>
                </div>
              );
            })}
          </div>
        </>
      )}
      {!statusValues && Object.keys(state.statusMap || {}).length === 0 && (
        <div className={styles.mutedHint}>
          « Analyser » liste chaque valeur réelle de statut avec son volume — vous les classez en trois clics, sans écrire de CASE.
        </div>
      )}
    </div>
  );
}
