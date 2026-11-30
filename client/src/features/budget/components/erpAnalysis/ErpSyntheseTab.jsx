import { Scale } from "lucide-react";
import { BUDGET_COLORS, FORECAST_META, RISK_META, formatEuroAmount, toneClass } from "./ErpAnalysisModel";
import { MiniBar, Panel, Pill } from "./ErpAnalysisPrimitives";
import styles from "./ErpAnalysisTabs.module.css";

function EquationCard({ item }) {
  if (item.op) return <span className={styles.equationOp}>{item.op}</span>;
  return (
    <div className={`${styles.equationCard} ${toneClass(item.c)}`}>
      <div className={styles.equationLabel}>{item.l}</div>
      <div className={`${styles.equationValue} ${toneClass(item.c)}`}>{formatEuroAmount(item.v)}</div>
    </div>
  );
}

export function ErpSyntheseTab({ result }) {
  const eq = result.equation || {};
  const totals = result.totals || {};
  const pointers = result.pointers || [];
  const engageSide = (eq.openEngage ?? 0) + (eq.engageFerme ?? 0);
  const factureSide = (eq.liquide ?? 0) + (eq.factureEnCours ?? 0);
  const retenu = Math.max(engageSide, factureSide);

  return (
    <>
      <Panel className={styles.panelBordered}>
        <div className={styles.equationHeader}><Scale size={15} color={BUDGET_COLORS.grey600} /><span className={styles.panelTitle}>Équation budgétaire — sans double comptage</span></div>
        <div className={styles.equationRow}>
          {[
            { l: "Restant", v: eq.remaining, c: (eq.remaining ?? 0) < 0 ? BUDGET_COLORS.red : BUDGET_COLORS.success },
            { op: "=" },
            { l: "Alloué", v: eq.allocated, c: BUDGET_COLORS.grey900 },
            { op: "−" },
            { l: "Liquidé", v: eq.liquide, c: BUDGET_COLORS.red },
          ].map((item) => <EquationCard key={item.l ?? item.op} item={item} />)}
          <div className={styles.statusPills}>
            <Pill meta={RISK_META[totals.currentStatus || totals.status] || RISK_META.ok} />
            <Pill meta={FORECAST_META[totals.forecastStatus] || FORECAST_META.ok} />
          </div>
        </div>
        <div className={styles.equationRow}>
          {[
            { l: "Disponible projeté", v: eq.disponibleProjete, c: (eq.disponibleProjete ?? 0) < 0 ? BUDGET_COLORS.red : BUDGET_COLORS.success },
            { op: "=" },
            { l: "Alloué", v: eq.allocated, c: BUDGET_COLORS.teal },
            { op: "−" },
            { l: "Engagement retenu", v: retenu, c: BUDGET_COLORS.info },
          ].map((item) => <EquationCard key={item.l ?? item.op} item={item} />)}
        </div>
        <div className={styles.tableNote}>
          Engagement retenu = max(engagé {formatEuroAmount(engageSide)}, facturé {formatEuroAmount(factureSide)}) — les deux vues du même engagement (tout ce qui est commandé vs tout ce qui est facturé), comptées une seule fois. · Disponible réel = alloué − liquidé = {formatEuroAmount(eq.disponibleReel)}.
        </div>
        {(eq.engageFerme ?? 0) > 0 && (
          <div className={styles.tableNote}>Dont engagé livré {formatEuroAmount(eq.engageFerme)} (commandes en statut final) · reste à liquider {formatEuroAmount(eq.resteALiquider)} (livré non encore facturé — dette à payer).</div>
        )}
      </Panel>

      <Panel>
        <div className={styles.tableWrap}>
          <table className={styles.table}>
            <thead>
              <tr className={styles.theadRow}>
                <th className={`${styles.th} ${styles.left}`}>Pointeur</th>
                <th className={styles.th}>Alloué</th>
                <th className={styles.th}>Engagé ouvert</th>
                <th className={styles.th}>Facture en cours</th>
                <th className={styles.th}>Liquidé</th>
                <th className={styles.th}>Restant</th>
                <th className={styles.th}>Disponible projeté</th>
                <th className={styles.th}>Taux</th>
                <th className={styles.th}>Statut actuel</th>
                <th className={styles.th}>Statut prévisionnel</th>
              </tr>
            </thead>
            <tbody>
              {pointers.length === 0 && <tr><td colSpan={10} className={`${styles.td} ${styles.center} ${styles.emptyCell}`}>Aucun pointeur budgétaire trouvé.</td></tr>}
              {pointers.map((pointer) => {
                const synthese = pointer.synthese || {};
                return (
                  <tr key={pointer.axisKey} className={styles.bodyRow}>
                    <td className={`${styles.td} ${styles.left}`}><div className={styles.axisKey}>{pointer.axisKey}</div>{pointer.label && <div className={styles.axisLabel}>{pointer.label}</div>}</td>
                    <td className={`${styles.td} ${styles.tdStrong} ${styles.toneGrey}`}>{formatEuroAmount(pointer.allocated)}</td>
                    <td className={`${styles.td} ${styles.toneInfo}`}>{formatEuroAmount(synthese.openEngage)}</td>
                    <td className={`${styles.td} ${styles.toneWarning}`}>{formatEuroAmount(synthese.factureEnCours)}</td>
                    <td className={`${styles.td} ${styles.toneRed}`}>{formatEuroAmount(synthese.liquide)}</td>
                    <td className={`${styles.td} ${styles.tdStrong} ${(synthese.remaining ?? 0) < 0 ? styles.toneRed : styles.toneSuccess}`}>{formatEuroAmount(synthese.remaining)}</td>
                    <td className={`${styles.td} ${styles.tdStrong} ${(synthese.disponibleProjete ?? 0) < 0 ? styles.toneRed : styles.toneSuccess}`}>{formatEuroAmount(synthese.disponibleProjete)}</td>
                    <td className={styles.td}><div className={styles.inlineRate}><MiniBar pct={synthese.consumptionRate || 0} exceeded={(synthese.currentStatus || synthese.status) === "exceeded"} /><span className={styles.rateLabel}>{Math.round(synthese.consumptionRate || 0)}%</span></div></td>
                    <td className={styles.td}><Pill meta={RISK_META[synthese.currentStatus || synthese.status] || RISK_META.ok} /></td>
                    <td className={styles.td}><Pill meta={FORECAST_META[synthese.forecastStatus] || FORECAST_META.ok} /></td>
                  </tr>
                );
              })}
              {pointers.length > 0 && <TotalRow totals={totals} />}
            </tbody>
          </table>
        </div>
      </Panel>
    </>
  );
}

function TotalRow({ totals }) {
  return (
    <tr className={styles.totalRow}>
      <td className={`${styles.td} ${styles.left} ${styles.tdTotal} ${styles.toneGrey}`}>Total</td>
      <td className={`${styles.td} ${styles.tdTotal} ${styles.toneGrey}`}>{formatEuroAmount(totals.allocated)}</td>
      <td className={`${styles.td} ${styles.tdTotal} ${styles.toneInfo}`}>{formatEuroAmount(totals.openEngage)}</td>
      <td className={`${styles.td} ${styles.tdTotal} ${styles.toneWarning}`}>{formatEuroAmount(totals.factureEnCours)}</td>
      <td className={`${styles.td} ${styles.tdTotal} ${styles.toneRed}`}>{formatEuroAmount(totals.liquide)}</td>
      <td className={`${styles.td} ${styles.tdTotal} ${(totals.remaining ?? 0) < 0 ? styles.toneRed : styles.toneSuccess}`}>{formatEuroAmount(totals.remaining)}</td>
      <td className={`${styles.td} ${styles.tdTotal} ${(totals.disponibleProjete ?? 0) < 0 ? styles.toneRed : styles.toneSuccess}`}>{formatEuroAmount(totals.disponibleProjete)}</td>
      <td className={styles.td}><div className={styles.inlineRate}><MiniBar pct={totals.consumptionRate || 0} exceeded={(totals.currentStatus || totals.status) === "exceeded"} /><span className={styles.rateLabel}>{Math.round(totals.consumptionRate || 0)}%</span></div></td>
      <td className={styles.td}><Pill meta={RISK_META[totals.currentStatus || totals.status] || RISK_META.ok} /></td>
      <td className={styles.td}><Pill meta={FORECAST_META[totals.forecastStatus] || FORECAST_META.ok} /></td>
    </tr>
  );
}
