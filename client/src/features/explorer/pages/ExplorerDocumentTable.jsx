import { COLORS } from "@/constants/colors";
import { EXT_STATUS_CFG } from "@/features/explorer/model/ExplorerConstants";
import { Icon } from "@/shared/ui/Icon";
import styles from "./ExplorerView.module.css";

function SortIcon({ column, sortDir, sortKey }) {
  return sortKey === column ? <span className={styles.sortIcon}>{sortDir === "asc" ? "▲" : "▼"}</span> : null;
}

function documentDetailLabels(isCommande, isInvoice) {
  if (isCommande) {
    return {
      ref: "Référence commande",
      supplier: "Fournisseur",
      date: "Date commande",
    };
  }
  if (isInvoice) {
    return {
      ref: "Référence facture",
      supplier: "Fournisseur",
      date: "Date facture",
    };
  }
  return {
    ref: "Référence document",
    supplier: "Groupe",
    date: "Date",
  };
}

export function ExplorerDocumentTable({ filtered, isCommande, isInvoice, labels, scorePct, sel, setSel, showOrgColumn, sortDir, sortKey, toggleSort, recordTypeOption }) {
  const detailLabels = documentDetailLabels(isCommande, isInvoice);

  return (
    <div className={styles.contentLayout}>
      <div className={`glass-card ${styles.tableCard}`}>
        <table className={styles.table}>
          <thead>
            <tr className={styles.theadRow}>
              <th className={`${styles.th} ${styles.thAlignLeft}`}>{labels.ref}</th>
              <th className={`${styles.th} ${styles.thSort} ${styles.thAlignLeft}`} onClick={() => toggleSort("supplier")}>{labels.supplier} <SortIcon column="supplier" sortDir={sortDir} sortKey={sortKey} /></th>
              <th className={`${styles.th} ${styles.thSort} ${styles.thAlignRight}`} onClick={() => toggleSort("amount")}>{labels.amount} <SortIcon column="amount" sortDir={sortDir} sortKey={sortKey} /></th>
              <th className={`${styles.th} ${styles.thSort} ${styles.thAlignLeft}`} onClick={() => toggleSort("date")}>{labels.date} <SortIcon column="date" sortDir={sortDir} sortKey={sortKey} /></th>
              {showOrgColumn && <th className={`${styles.th} ${styles.thAlignLeft}`}>{labels.org}</th>}
              <th className={`${styles.th} ${styles.thAlignLeft}`}>{labels.extStatus}</th>
              <th className={`${styles.th} ${styles.thAlignLeft}`}>{labels.status}</th>
            </tr>
          </thead>
          <tbody>
            {filtered.length === 0 && (
              <tr>
                <td colSpan={showOrgColumn ? 7 : 6} className={styles.emptyCell}>
                  Aucun document {recordTypeOption.singular} trouvé
                </td>
              </tr>
            )}
            {filtered.slice(0, 1000).map((item) => {
              let statusConfig = EXT_STATUS_CFG[item.extStatus || ""] || { label: item.extStatus || "—", cls: "badge-mute" };
              if (isCommande) {
                const isOverBudget = item.status === "OVER_BUDGET";
                statusConfig = { label: isOverBudget ? "Dépassement" : "OK", cls: isOverBudget ? "badge-red" : "badge-ok" };
              }
              const isSelected = sel?.id === item.id;
              let statusContent = <span className="badge badge-ok">Normal</span>;
              if (isCommande) {
                statusContent = <span className={`badge ${statusConfig.cls}`}>{item.status === "OVER_BUDGET" ? "À surveiller" : "Budget OK"}</span>;
              } else if (item.status === "anomaly") {
                statusContent = <span className="badge badge-red">{item.anomalyType || "Anomalie"} · {scorePct(item.score).toFixed(0)}%</span>;
              }
              return (
                <tr key={item.id || item.invoice_ref} onClick={() => setSel(isSelected ? null : item)} className={`table-row${isSelected ? " selected" : ""} ${styles.dataRow}`}>
                  <td className={styles.refCell}>{item.reference || item.invoice_ref || item.commandeRef}</td>
                  <td className={styles.supplierCell}>{item.supplier || item.supplierName || item.supplier_code || item.groupLabel || item.groupKey}</td>
                  <td className={styles.amountCell}>{(item.amount || item.orderedAmount || 0).toLocaleString("fr-FR", { minimumFractionDigits: 2 })} €</td>
                  <td className={styles.dateCell}>{item.date || item.invoice_date || item.commandeDate}</td>
                  {showOrgColumn && <td className={styles.orgCell}>{isCommande ? item.budgetCode : item.establishment || item.source || "—"}</td>}
                  <td className={styles.badgeCell}><span className={`badge ${statusConfig.cls}`}>{isCommande ? statusConfig.label : item.extStatus || "—"}</span></td>
                  <td className={styles.badgeCell}>
                    {statusContent}
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
      {sel && (
        <div className={`glass-card fade-in ${styles.detailPanel}`}>
          <div className={styles.detailHeader}>
            <div>
              <p className={styles.detailSupplier}>{sel.supplier || sel.supplierName || sel.groupLabel || sel.groupKey}</p>
              <p className={styles.detailRef}>{sel.reference || sel.invoice_ref || sel.commandeRef}</p>
            </div>
            <button onClick={() => setSel(null)} className={`btn-icon ${styles.closeBtn}`}><Icon name="x" size={14} color={COLORS.grey500} /></button>
          </div>
          <div className={styles.detailBody}>
            <p className={styles.detailTitle}>Détails</p>
            {[
              [detailLabels.ref, sel.reference || sel.invoice_ref || sel.commandeRef],
              [detailLabels.supplier, sel.supplier || sel.supplierName || sel.supplier_code || sel.groupLabel || sel.groupKey],
              ["Montant", `${(sel.amount || sel.orderedAmount || 0).toLocaleString("fr-FR", { minimumFractionDigits: 2 })} €`],
              [detailLabels.date, sel.date || sel.invoice_date || sel.commandeDate],
              ["Statut", sel.extStatus || sel.status],
              ...(sel.label ? [["Libellé", sel.label]] : []),
              ...(sel.budgetCode ? [["Code budget", sel.budgetCode]] : []),
              ...Object.entries(sel.extraFields || {}).map(([key, value]) => [key, value]),
            ].filter(([, value]) => value != null && String(value).trim() !== "" && String(value) !== "—").map(([field, value]) => (
              <div key={field} className={styles.detailRow}>
                <div className={styles.detailFieldWrap}>
                  <span className={styles.detailField}>{field}</span>
                </div>
                <span className={styles.detailValue}>{String(value)}</span>
              </div>
            ))}
            {sel.status === "anomaly" && (
              <div className={styles.anomalyBox}>
                <p className={styles.anomalyTitle}>Anomalie détectée</p>
                <p className={styles.anomalyTextTop}>Type : {sel.anomalyType || "—"}</p>
                <p className={styles.anomalyText}>Score : {scorePct(sel.score).toFixed(0)}%</p>
                {sel.explanation && <p className={styles.anomalyTextTop}>{sel.explanation}</p>}
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  );
}
