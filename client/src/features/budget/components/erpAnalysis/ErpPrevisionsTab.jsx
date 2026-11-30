import { Calendar } from "lucide-react";
import { Bar, CartesianGrid, ComposedChart, Legend, Line, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import { BUDGET_COLORS, KIND_META, RISK_META, fmt, fmtFrDate, formatEuroAmount, monthLabel, resultDate } from "./ErpAnalysisModel";
import { Kpi, Panel, Pill } from "./ErpAnalysisPrimitives";
import styles from "./ErpAnalysisTabs.module.css";

export function ErpPrevisionsTab({ result }) {
  const totals = result.totals || {};
  const pointers = result.pointers || [];
  const forecast = result.monthlyForecast || [];
  const risky = pointers.filter(pointer => pointer.forecast?.riskStatus !== "ok");
  const targetDate = resultDate(result, "targetDate");
  const data = forecast.map(month => ({
    name: monthLabel(month),
    actualEngage: month.actualEngage ?? 0,
    actualFactureEnCours: month.actualFactureEnCours ?? 0,
    actualLiquide: month.actualLiquide ?? 0,
    forecastEngage: month.forecastEngage,
    forecastLiquide: month.forecastLiquide,
    cumulativeRemaining: month.cumulativeRemaining,
  }));
  const sortedRisk = [...pointers].sort((a, b) => {
    const riskA = a.forecast?.estimatedThresholdReachDate || "9999";
    const riskB = b.forecast?.estimatedThresholdReachDate || "9999";
    if (riskA !== riskB) return riskA.localeCompare(riskB);
    return (a.forecast?.projectedRemainingAtFiscalEnd ?? 0) - (b.forecast?.projectedRemainingAtFiscalEnd ?? 0);
  });

  return (
    <>
      <div className={styles.kpiRow}>
        <Kpi label="Restant projeté à la cible" value={formatEuroAmount(totals.projectedRemaining)} sub={`Cible : ${fmtFrDate(targetDate)}`} accent={(totals.projectedRemaining ?? 0) < 0 ? BUDGET_COLORS.red : BUDGET_COLORS.success} />
        <Kpi label="Engagé projeté" value={formatEuroAmount(totals.projectedEngage)} sub="Prévision propre aux commandes" accent={KIND_META.engage.color} />
        <Kpi label="Facture en cours" value={formatEuroAmount(totals.projectedFactureEnCours ?? totals.factureEnCours)} sub="Factures reçues non validées" accent={KIND_META.factureEnCours.color} />
        <Kpi label="Liquidé projeté" value={formatEuroAmount(totals.projectedLiquide)} sub="Prévision propre aux factures" accent={KIND_META.liquide.color} />
        <Kpi label="Disponible projeté" value={formatEuroAmount(totals.disponibleProjete)} sub="alloué − max(engagé, facturé)" accent={(totals.disponibleProjete ?? 0) < 0 ? BUDGET_COLORS.red : BUDGET_COLORS.success} />
        <Kpi label="Date d'épuisement estimée" value={result.estimatedGlobalThresholdReachDate ? fmtFrDate(result.estimatedGlobalThresholdReachDate) : "—"} sub={result.estimatedGlobalThresholdReachDate ? "Premier pointeur atteignant son enveloppe" : "Aucun dépassement prévu sur l'exercice"} accent={result.estimatedGlobalThresholdReachDate ? BUDGET_COLORS.warning : BUDGET_COLORS.success} />
      </div>

      <Panel>
        <div className={styles.chartTitle}>Prévision engagé + facture en cours + liquidé — réel, projeté, restant cumulé</div>
        <ResponsiveContainer width="100%" height={240}>
          <ComposedChart data={data} margin={{ top: 5, right: 10, bottom: 0, left: 0 }}>
            <CartesianGrid strokeDasharray="3 3" stroke="rgba(0,0,0,.07)" />
            <XAxis dataKey="name" tick={{ fontSize: 10, fill: BUDGET_COLORS.grey400 }} />
            <YAxis yAxisId="amount" tick={{ fontSize: 10, fill: BUDGET_COLORS.grey400 }} tickFormatter={fmt} />
            <YAxis yAxisId="remaining" orientation="right" tick={{ fontSize: 10, fill: BUDGET_COLORS.grey400 }} tickFormatter={fmt} />
            <Tooltip contentClassName={styles.chartTooltip} formatter={(value, name) => [formatEuroAmount(value), ({
              actualEngage: "Engagé réel", actualFactureEnCours: "Facture en cours", actualLiquide: "Liquidé réel",
              forecastEngage: "Engagé prévu", forecastLiquide: "Liquidé prévu", cumulativeRemaining: "Restant cumulé",
            })[name] || name]} />
            <Legend className={styles.legend} formatter={name => ({
              actualEngage: "Engagé réel", actualFactureEnCours: "Facture en cours", actualLiquide: "Liquidé réel",
              forecastEngage: "Engagé prévu", forecastLiquide: "Liquidé prévu", cumulativeRemaining: "Restant cumulé",
            })[name] || name} />
            <Bar yAxisId="amount" dataKey="actualEngage" stackId="a" fill={KIND_META.engage.color} fillOpacity={0.75} radius={[0, 0, 0, 0]} />
            <Bar yAxisId="amount" dataKey="actualFactureEnCours" stackId="a" fill={KIND_META.factureEnCours.color} fillOpacity={0.75} radius={[0, 0, 0, 0]} />
            <Bar yAxisId="amount" dataKey="actualLiquide" stackId="a" fill={KIND_META.liquide.color} fillOpacity={0.75} radius={[4, 4, 0, 0]} />
            <Line yAxisId="amount" dataKey="forecastEngage" stroke={KIND_META.engage.color} strokeDasharray="5 4" strokeWidth={2} dot={false} connectNulls />
            <Line yAxisId="amount" dataKey="forecastLiquide" stroke={KIND_META.liquide.color} strokeDasharray="5 4" strokeWidth={2} dot={false} connectNulls />
            <Line yAxisId="remaining" dataKey="cumulativeRemaining" stroke={BUDGET_COLORS.grey600} strokeWidth={2} dot={false} />
          </ComposedChart>
        </ResponsiveContainer>
        <div className={styles.chartNote}>Le dépassement projeté additionne le liquidé projeté, l'engagé courant et la facture en cours.</div>
      </Panel>

      <Panel>
        <div className={styles.riskHeader}><Calendar size={14} color={BUDGET_COLORS.grey600} /><span className={styles.panelTitle}>Risque par pointeur</span><span className={styles.riskCount}>{risky.length} pointeur(s) à surveiller</span></div>
        <div className={styles.tableWrap}>
          <table className={styles.table}>
            <thead>
              <tr className={styles.theadRow}>
                <th className={`${styles.th} ${styles.left}`}>Pointeur</th>
                <th className={styles.th}>Engagé projeté (fin)</th>
                <th className={styles.th}>Facture en cours</th>
                <th className={styles.th}>Liquidé projeté (fin)</th>
                <th className={styles.th}>Restant projeté (fin)</th>
                <th className={styles.th}>Disponible projeté (fin)</th>
                <th className={styles.th}>Seuil atteint le</th>
                <th className={styles.th}>Risque</th>
              </tr>
            </thead>
            <tbody>
              {sortedRisk.length === 0 && <tr><td colSpan={8} className={`${styles.td} ${styles.center} ${styles.emptyCell}`}>Aucun pointeur budgétaire trouvé.</td></tr>}
              {sortedRisk.map((pointer) => {
                const forecastData = pointer.forecast || {};
                return (
                  <tr key={pointer.axisKey} className={styles.bodyRow}>
                    <td className={`${styles.td} ${styles.left}`}><div className={styles.axisKey}>{pointer.axisKey}</div><div className={`${styles.riskMessage} ${forecastData.riskStatus === "ok" ? styles.riskMessageOk : ""}`}>{forecastData.riskMessage}</div></td>
                    <td className={`${styles.td} ${styles.toneInfo}`}>{formatEuroAmount(forecastData.projectedEngageAtFiscalEnd)}</td>
                    <td className={`${styles.td} ${styles.toneWarning}`}>{formatEuroAmount(forecastData.projectedFactureEnCoursAtFiscalEnd)}</td>
                    <td className={`${styles.td} ${styles.toneRed}`}>{formatEuroAmount(forecastData.projectedLiquideAtFiscalEnd)}</td>
                    <td className={`${styles.td} ${styles.tdStrong} ${(forecastData.projectedRemainingAtFiscalEnd ?? 0) < 0 ? styles.toneRed : styles.toneSuccess}`}>{formatEuroAmount(forecastData.projectedRemainingAtFiscalEnd)}</td>
                    <td className={`${styles.td} ${styles.tdStrong} ${(forecastData.projectedDisponibleAtFiscalEnd ?? 0) < 0 ? styles.toneRed : styles.toneSuccess}`}>{formatEuroAmount(forecastData.projectedDisponibleAtFiscalEnd)}</td>
                    <td className={`${styles.td} ${forecastData.estimatedThresholdReachDate ? styles.toneWarning : styles.toneGrey400}`}>{forecastData.estimatedThresholdReachDate ? fmtFrDate(forecastData.estimatedThresholdReachDate) : "—"}</td>
                    <td className={styles.td}><Pill meta={RISK_META[forecastData.riskStatus] || RISK_META.ok} /></td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      </Panel>
    </>
  );
}
