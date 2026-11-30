import { CheckCircle2 } from "lucide-react";
import { cx } from "./adapterSqlWorkbenchUtils";
import styles from "./AdapterSqlWorkbench.module.css";

export function AdapterSqlDimensionsBlock({ axisNameSuggestions, dims, mode, setDimLabel, state, toggleIn }) {
  return (
    <>
      {mode === "document" && dims.length > 0 && (
        <div className={styles.dimsBlock}>
          <div className={styles.blockHeader}>
            <span className={styles.blockTitle}>Dimensions ({dims.length})</span>
            <span className={styles.blockSubtitle}>
              Chaque colonne sans rôle est une dimension : stockée avec le document, candidate au regroupement des séries et au pointeur budgétaire.
            </span>
          </div>
          <div className={styles.dimsHeaderRow}>
            <span>Colonne</span>
            <span>Libellé affiché (optionnel)</span>
            <span className={styles.dimsCheckHead}>Série</span>
            <span className={styles.dimsCheckHead}>Pointeur budget</span>
          </div>
          {dims.map((col) => (
            <div key={col} className={styles.dimRow}>
              <span className={cx("mono", styles.dimCol)}>{col}</span>
              <input className={cx("input", styles.dimLabelInput)} value={state.dimLabels?.[col] || ""} onChange={(event) => setDimLabel(col, event.target.value)} placeholder={col} aria-label={`Libellé affiché pour ${col}`} />
              <label className={styles.dimCheck}>
                <span className="sr-only">Utiliser {col} pour la série</span>
                <input type="checkbox" checked={(state.groupByCols || []).includes(col)} onChange={() => toggleIn("groupByCols", col)} />
              </label>
              <label className={styles.dimCheck}>
                <span className="sr-only">Utiliser {col} pour le pointeur budget</span>
                <input type="checkbox" checked={(state.budgetAxisCols || []).includes(col)} onChange={() => toggleIn("budgetAxisCols", col)} />
              </label>
            </div>
          ))}
          <div className={styles.dimsFooter}>
            <span>
              <b>Série</b> : {state.groupByCols?.length ? state.groupByCols.join(" × ") : "aucune — requis"}
              {" · "}
              <b>Pointeur budget</b> : {state.budgetAxisCols?.length ? state.budgetAxisCols.map((col) => state.dimLabels?.[col] || col).join(" + ") : "aucun (pipeline hors budget)"}
            </span>
            <span className={styles.dimsProfilerNote}>
              Pointeur : donnez le même libellé ici et sur l'axe budget (ex : « centre ») — c'est par ce nom que la consommation s'aligne. Le profileur pourra recommander le meilleur regroupement.
            </span>
          </div>
        </div>
      )}

      {mode === "budget" && (state.axisCols || []).length > 0 && (
        <div className={styles.dimsBlock}>
          <div className={styles.blockHeader}>
            <span className={styles.blockTitle}>Axes du pointeur ({state.axisCols.length})</span>
            <span className={styles.blockSubtitle}>
              Donnez à chaque axe le même nom que sur les pipelines facture/commande (ex : ptrcle1 → « centre ») — c'est par ce nom que la consommation s'aligne sur l'allocation.
            </span>
          </div>
          {(state.axisCols || []).map((col) => {
            const current = state.dimLabels?.[col] || "";
            const matched = axisNameSuggestions.includes(current || col);
            return (
              <div key={col} className={styles.axisRow}>
                <span className={cx("mono", styles.dimCol)}>{col}</span>
                <div className={styles.axisNameCell}>
                  <input className={cx("input", styles.dimLabelInput)} value={current} onChange={(event) => setDimLabel(col, event.target.value)} placeholder={col} aria-label={`Nom du pointeur budget pour ${col}`} />
                  {axisNameSuggestions.length > 0 && (
                    <div className={styles.axisSuggestions}>
                      {matched && <CheckCircle2 size={12} className={styles.axisMatchedIcon} />}
                      {!matched && axisNameSuggestions.map((name) => (
                        <button key={name} type="button" className={styles.axisSuggestionChip} onClick={() => setDimLabel(col, name)}>
                          {name}
                        </button>
                      ))}
                    </div>
                  )}
                </div>
              </div>
            );
          })}
        </div>
      )}
    </>
  );
}
