import { useEffect, useMemo, useRef, useState } from "react";
import { AlertTriangle, Loader2, Play } from "lucide-react";
import { adapterDistinctValues, previewAdapterSql } from "@/features/integrations/api/IntegrationAdminApi";
import { dimensionColumns, suggestBudgetRoles, suggestDocumentRoles } from "@/features/integrations/model/adapterWorkbenchModel";
import { validateReadOnlySelect } from "@/features/integrations/model/sqlSelectGuard";
import { AdapterSqlDimensionsBlock } from "./AdapterSqlDimensionsBlock";
import { SqlEditor } from "./AdapterSqlEditor";
import { AdapterSqlResultGrid } from "./AdapterSqlResultGrid";
import { AdapterSqlStatusBlock } from "./AdapterSqlStatusBlock";
import { cx } from "./adapterSqlWorkbenchUtils";
import styles from "./AdapterSqlWorkbench.module.css";

export function AdapterSqlWorkbench({ mode = "document", connection, state, onState, sqlPlaceholder, axisNameSuggestions = [] }) {
  const [running, setRunning] = useState(false);
  const [runError, setRunError] = useState(null);
  const [rows, setRows] = useState([]);
  const [columns, setColumns] = useState(state.adapterColumns || []);
  const [hasRun, setHasRun] = useState(false);
  const [menuCol, setMenuCol] = useState(null);
  const [statusValues, setStatusValues] = useState(null);
  const [statusLoading, setStatusLoading] = useState(false);
  const [statusError, setStatusError] = useState(null);
  const menuRef = useRef(null);

  useEffect(() => {
    if (!menuCol) return;
    const close = (event) => {
      if (menuRef.current && !menuRef.current.contains(event.target)) setMenuCol(null);
    };
    document.addEventListener("mousedown", close);
    return () => document.removeEventListener("mousedown", close);
  }, [menuCol]);

  const connectorPayload = useMemo(
    () => ({
      jdbcUrl: connection?.jdbcUrl,
      jdbcUsername: connection?.jdbcUsername,
      jdbcPassword: connection?.jdbcPassword,
      jdbcDriverClassName: connection?.jdbcDriverClassName || "org.postgresql.Driver",
      apiEndpoint: connection?.apiEndpoint,
      apiAuthHeader: connection?.apiAuthHeader,
      apiAuthToken: connection?.apiAuthToken,
      connectionType: connection?.connectionType || "jdbc",
      name: connection?.name || "workbench",
    }),
    [connection],
  );

  const patch = (patchValue) => onState({ ...state, ...patchValue });
  const run = async () => {
    if (!state.adapterSql?.trim() || running) return;
    // Frontend guard (server SqlSelectGuard stays authoritative): block non read-only SQL before it leaves the browser.
    const guard = validateReadOnlySelect(state.adapterSql);
    if (!guard.ok) {
      setRunError(guard.error);
      setRows([]);
      return;
    }
    setRunning(true);
    setRunError(null);
    try {
      const res = await previewAdapterSql({
        connector: connectorPayload,
        sql: state.adapterSql,
        limit: 50,
        csvTables: connection?.csvTables,
      });
      if (res.status !== "ok") {
        setRunError(res.message || "Erreur inconnue");
        setRows([]);
        return;
      }
      const cols = res.columns || [];
      const sample = res.sample || [];
      setRows(sample);
      setColumns(cols);
      setHasRun(true);
      const keptRoles = Object.fromEntries(Object.entries(state.roles || {}).filter(([, column]) => cols.includes(column)));
      let suggested = keptRoles;
      if (!Object.keys(keptRoles).length) {
        suggested = mode === "budget" ? suggestBudgetRoles(cols, sample) : suggestDocumentRoles(cols, sample);
      }
      patch({
        adapterColumns: cols,
        roles: suggested,
        ...(mode === "budget"
          ? { axisCols: (state.axisCols || []).filter((column) => cols.includes(column)) }
          : {
              groupByCols: (state.groupByCols || []).filter((column) => cols.includes(column)),
              budgetAxisCols: (state.budgetAxisCols || []).filter((column) => cols.includes(column)),
            }),
      });
    } catch (error) {
      setRunError(error.message || String(error));
      setRows([]);
    } finally {
      setRunning(false);
    }
  };
  const assignRole = (roleId, col) => {
    setMenuCol(null);
    if (mode === "budget" && roleId === "axis") {
      const current = state.axisCols || [];
      const next = current.includes(col) ? current.filter((column) => column !== col) : [...current, col];
      const roles = Object.fromEntries(Object.entries(state.roles || {}).filter(([, column]) => column !== col));
      patch({ axisCols: next, roles });
      return;
    }
    const roles = { ...state.roles };
    const wasHere = roles[roleId] === col;
    Object.keys(roles).forEach((role) => { if (roles[role] === col) delete roles[role]; });
    if (!wasHere && roleId !== "none") roles[roleId] = col;
    const patchValue = { roles };
    if (mode === "budget") patchValue.axisCols = (state.axisCols || []).filter((column) => column !== col);
    if (roleId === "status" || wasHere) setStatusValues(null);
    patch(patchValue);
  };
  const analyzeStatuses = async () => {
    const statusCol = state.roles?.status;
    if (!statusCol || statusLoading) return;
    setStatusLoading(true);
    setStatusError(null);
    try {
      const res = await adapterDistinctValues({ connector: connectorPayload, sql: state.adapterSql, column: statusCol, csvTables: connection?.csvTables });
      if (res.status !== "ok") {
        setStatusError(res.message || "Erreur inconnue");
        return;
      }
      const values = res.values || [];
      setStatusValues(values);
      const map = { ...state.statusMap };
      values.forEach((value) => {
        const key = value.value == null ? "" : String(value.value);
        if (!map[key]) map[key] = key === "" ? "REJECTED" : "PROVISIONAL";
      });
      patch({ statusMap: map });
    } catch (error) {
      setStatusError(error.message || String(error));
    } finally {
      setStatusLoading(false);
    }
  };
  const setStatusClass = (value, statusClass) => {
    patch({ statusMap: { ...state.statusMap, [value]: statusClass } });
  };
  const setDimLabel = (col, label) => {
    const dimLabels = { ...state.dimLabels };
    if (label?.trim()) dimLabels[col] = label;
    else delete dimLabels[col];
    patch({ dimLabels });
  };
  const toggleIn = (field, col) => {
    const current = state[field] || [];
    patch({ [field]: current.includes(col) ? current.filter((column) => column !== col) : [...current, col] });
  };
  const dims = mode === "budget" ? [] : dimensionColumns(columns, state.roles || {});

  return (
    <div className={styles.workbench}>
      <div className={styles.editorBlock}>
        <SqlEditor value={state.adapterSql} onChange={(value) => patch({ adapterSql: value })} onRun={run} placeholder={sqlPlaceholder} />
        <div className={styles.runBar}>
          <button type="button" className={cx("btn btn-primary", styles.runButton)} onClick={run} disabled={running || !state.adapterSql?.trim()}>
            {running ? <Loader2 size={13} className={styles.spin} /> : <Play size={13} />}
            Exécuter
            <span className={styles.runShortcut}>Ctrl+Entrée</span>
          </button>
          <div className={styles.runHint}>
            Lecture seule — 50 lignes d'aperçu. Collez la requête telle que votre responsable data l'a écrite : aucun alias imposé, pas de CASE, pas de filtre défensif.
          </div>
        </div>
        {runError && (
          <div className={styles.errorBox}>
            <AlertTriangle size={13} />
            <pre className={styles.errorText}>{runError}</pre>
          </div>
        )}
      </div>

      <AdapterSqlResultGrid
        assignRole={assignRole}
        columns={columns}
        hasRun={hasRun}
        menuCol={menuCol}
        menuRef={menuRef}
        mode={mode}
        rows={rows}
        setMenuCol={setMenuCol}
        state={state}
      />
      <AdapterSqlStatusBlock
        analyzeStatuses={analyzeStatuses}
        mode={mode}
        setStatusClass={setStatusClass}
        state={state}
        statusError={statusError}
        statusLoading={statusLoading}
        statusValues={statusValues}
      />
      <AdapterSqlDimensionsBlock
        axisNameSuggestions={axisNameSuggestions}
        dims={dims}
        mode={mode}
        setDimLabel={setDimLabel}
        state={state}
        toggleIn={toggleIn}
      />
    </div>
  );
}
