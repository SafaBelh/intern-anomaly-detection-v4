import { AlertTriangle, CheckCircle2, ChevronDown, Tags } from "lucide-react";
import { columnRole, cx, roleBadgeClass, roleDefs, ROLE_BADGE_CLASS } from "./adapterSqlWorkbenchUtils";
import styles from "./AdapterSqlWorkbench.module.css";

export function AdapterSqlResultGrid({ assignRole, columns, hasRun, menuCol, menuRef, mode, rows, setMenuCol, state }) {
  if (columns.length === 0) return null;

  const defs = roleDefs(mode);
  const requiredRoles = mode === "budget" ? ["axis", "year", "allocated"] : ["key", "date", "amount", "status"];
  const roleFilled = (role) => (role === "axis" ? (state.axisCols || []).length > 0 : Boolean(state.roles?.[role]));

  return (
    <div className={styles.gridBlock}>
      <div className={styles.blockHeader}>
        <Tags size={12} />
        <span className={styles.blockTitle}>Cliquez sur chaque colonne pour lui donner son rôle</span>
        <div className={styles.contractChips}>
          {requiredRoles.map((role) => {
            const def = defs.find((item) => item.id === role);
            const ok = roleFilled(role);
            return (
              <span key={role} className={cx(styles.contractChip, ok && styles.contractChipOk)}>
                {ok ? <CheckCircle2 size={11} /> : <AlertTriangle size={11} />} {def?.label || role}
              </span>
            );
          })}
        </div>
      </div>
      <div className={styles.gridScroll}>
        <table className={styles.grid}>
          <thead>
            <tr>
              {columns.map((col) => {
                const role = columnRole(mode, state, col);
                const def = defs.find((item) => item.id === role);
                let roleShort = def?.short;
                if (!roleShort) {
                  roleShort = mode === "budget" ? "—" : "DIMENSION";
                }
                return (
                  <th key={col} className={styles.gridTh}>
                    <button type="button" className={styles.colButton} onClick={() => setMenuCol(menuCol === col ? null : col)}>
                      <span className={styles.colName}>{col}</span>
                      <span className={cx(styles.roleBadge, roleBadgeClass(role))}>
                        {roleShort}
                        <ChevronDown size={9} />
                      </span>
                    </button>
                    {menuCol === col && (
                      <div ref={menuRef} className={styles.roleMenu}>
                        {defs.map((roleDef) => {
                          const active = roleDef.multi ? (state.axisCols || []).includes(col) : state.roles?.[roleDef.id] === col;
                          return (
                            <button key={roleDef.id} type="button" className={cx(styles.roleMenuItem, active && styles.roleMenuItemActive)} onClick={() => assignRole(roleDef.id, col)}>
                              <span className={cx(styles.roleBadge, styles[ROLE_BADGE_CLASS[roleDef.id]])}>{roleDef.short}</span>
                              <span className={styles.roleMenuLabel}>
                                {roleDef.label}
                                <span className={styles.roleMenuHint}>{roleDef.hint}</span>
                              </span>
                              {active && <CheckCircle2 size={12} className={styles.roleMenuCheck} />}
                            </button>
                          );
                        })}
                        <button type="button" className={styles.roleMenuItem} onClick={() => assignRole("none", col)}>
                          <span className={cx(styles.roleBadge, styles.badgeDim)}>{mode === "budget" ? "—" : "DIM"}</span>
                          <span className={styles.roleMenuLabel}>
                            {mode === "budget" ? "Aucun rôle (ignorée)" : "Dimension"}
                            <span className={styles.roleMenuHint}>
                              {mode === "budget" ? "La colonne n'est pas importée." : "Persistée avec le document ; candidate au regroupement et au pointeur."}
                            </span>
                          </span>
                        </button>
                      </div>
                    )}
                  </th>
                );
              })}
            </tr>
          </thead>
          <tbody>
            {rows.slice(0, 8).map((row) => (
              <tr key={columns.map((col) => String(row?.[col] ?? "")).join("|")}>
                {columns.map((col) => (
                  <td key={col} className={styles.gridTd}>
                    {row?.[col] == null || row[col] === "" ? <span className={styles.nullValue}>∅</span> : String(row[col])}
                  </td>
                ))}
              </tr>
            ))}
            {rows.length === 0 && hasRun && (
              <tr>
                <td className={styles.gridEmpty} colSpan={columns.length}>La requête n'a renvoyé aucune ligne.</td>
              </tr>
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
}
