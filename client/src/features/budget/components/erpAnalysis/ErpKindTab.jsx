import { useState } from "react";
import { AlertTriangle, ChevronRight } from "lucide-react";
import { BUDGET_COLORS, KIND_META, KIND_NOTE, KIND_PROJECTED_KEY, KIND_TOTAL_KEY, PACE_META, fmtFrDate, formatEuroAmount, resultDate, toneClass } from "./ErpAnalysisModel";
import { FragmentRow, Kpi, Panel, Pill } from "./ErpAnalysisPrimitives";
import { PointerDrawer } from "../panels/PointerDrawer";
import { kindForPointer } from "./erpKindAggregation";
import styles from "./ErpAnalysisTabs.module.css";

export function ErpKindTab({ result, kindKey }) {
  const [expanded, setExpanded] = useState(null);
  const meta = KIND_META[kindKey];
  const pointers = result.pointers || [];
  const totals = result.totals || {};
  const num = (value) => Number(value) || 0;
  const kindOf = (pointer) => kindForPointer(pointer, kindKey);
  const total = kindKey === "engage" ? pointers.reduce((sum, pointer) => sum + num(kindOf(pointer).totalInPeriod), 0) : totals[KIND_TOTAL_KEY[kindKey]];
  const projected = totals[KIND_PROJECTED_KEY[kindKey]] ?? total;
  const expectedValues = pointers.map((pointer) => kindOf(pointer).expectedToDate).filter((value) => value != null);
  const expectedToDate = expectedValues.length > 0 ? expectedValues.reduce((sum, value) => sum + num(value), 0) : null;
  const abnormal = pointers.filter(pointer => kindOf(pointer).paceStatus === "anormal");
  const periodStart = resultDate(result, "periodStart");
  const consumedUntil = resultDate(result, "consumedUntil");
  const targetDate = resultDate(result, "targetDate");

  return (
    <>
      <div className={styles.kpiRow}>
        <Kpi label={`${meta.title} sur l'exercice`} value={formatEuroAmount(total)} sub={`Période ${fmtFrDate(periodStart)} → ${fmtFrDate(consumedUntil)}`} accent={meta.color} />
        <Kpi label="Attendu à date" value={formatEuroAmount(expectedToDate)} sub="Selon le rythme historique / saisonnalité" />
        <Kpi label="Projeté à la cible" value={formatEuroAmount(projected)} sub={`Cible : ${fmtFrDate(targetDate)}`} />
        <Kpi label="Rythme anormal" value={String(abnormal.length)} sub={abnormal.length > 0 ? "pointeur(s) au-dessus du rythme attendu" : "Aucun pointeur au-dessus du rythme"} accent={abnormal.length > 0 ? BUDGET_COLORS.red : BUDGET_COLORS.success} />
      </div>
      {abnormal.length > 0 && (
        <Panel className={styles.panelDanger}>
          <div className={styles.alertHeader}><AlertTriangle size={14} color={BUDGET_COLORS.red} /><span className={styles.alertTitle}>Pointeurs en rythme anormal</span></div>
          {abnormal.map((pointer) => (
            <div key={pointer.axisKey} className={styles.alertRow}>
              <span className={styles.strongText}>{pointer.axisKey}</span>
              <span className={styles.mutedText}> — {kindOf(pointer).paceMessage}</span>
            </div>
          ))}
        </Panel>
      )}
      <Panel>
        <div className={styles.tableWrap}>
          <table className={styles.table}>
            <thead>
              <tr className={styles.theadRow}>
                <th className={`${styles.th} ${styles.left}`}>Pointeur</th>
                <th className={styles.th}>{meta.title} réel</th>
                <th className={styles.th}>Attendu à date</th>
                <th className={styles.th}>Écart</th>
                <th className={styles.th}>Rythme</th>
                <th className={styles.th}>Projection cible</th>
                <th className={styles.th}>Projection fin d'exercice</th>
              </tr>
            </thead>
            <tbody>
              {pointers.length === 0 && <tr><td colSpan={7} className={`${styles.td} ${styles.center} ${styles.emptyCell}`}>Aucun pointeur budgétaire trouvé.</td></tr>}
              {pointers.map((pointer, index) => {
                const kind = kindOf(pointer);
                const expected = Number(kind.expectedToDate) || 0;
                const deviation = expected > 0 ? ((Number(kind.totalInPeriod) || 0) - expected) / expected * 100 : null;
                const deviationSign = deviation != null && deviation > 0 ? "+" : "";
                const deviationText = deviation == null ? "—" : `${deviationSign}${Math.round(deviation)} %`;
                const isOpen = expanded === index;
                return (
                  <FragmentRow key={pointer.axisKey}>
                    <tr onClick={() => setExpanded(isOpen ? null : index)} className={`${styles.bodyRow} ${styles.clickableRow} ${isOpen ? styles.bodyRowOpen : ""}`}>
                      <td className={`${styles.td} ${styles.left}`}>
                        <div className={styles.pointerCell}>
                          <ChevronRight size={11} color={BUDGET_COLORS.grey400} className={`${styles.chevron} ${isOpen ? styles.chevronOpen : ""}`} />
                          <div><div className={styles.axisKey}>{pointer.axisKey}</div>{pointer.label && <div className={styles.axisLabel}>{pointer.label}</div>}</div>
                        </div>
                      </td>
                      <td className={`${styles.td} ${styles.tdStrong} ${toneClass(meta.color)}`}>{formatEuroAmount(kind.totalInPeriod)}</td>
                      <td className={styles.td}>{formatEuroAmount(kind.expectedToDate)}</td>
                      <td className={`${styles.td} ${deviation != null && deviation > 0 ? styles.toneRed : styles.toneGrey600}`}>{deviationText}</td>
                      <td className={styles.td}><Pill meta={PACE_META[kind.paceStatus] || PACE_META.insuffisant} /></td>
                      <td className={styles.td}>{formatEuroAmount(kind.projectedAtTarget)}</td>
                      <td className={styles.td}>{formatEuroAmount(kind.projectedAtFiscalEnd)}</td>
                    </tr>
                    {isOpen && <tr className={styles.detailRow}><td colSpan={7} className={styles.detailCell}><PointerDrawer pointer={pointer} kindKey={kindKey} /></td></tr>}
                  </FragmentRow>
                );
              })}
            </tbody>
          </table>
        </div>
        <div className={styles.tableNote}>{KIND_NOTE[kindKey]}</div>
      </Panel>
    </>
  );
}
