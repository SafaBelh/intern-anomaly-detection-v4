import { ActualVsExpectedChart } from "../charts/ActualVsExpectedChart";
import { KIND_META, fmt, fmtFrDate, formatEuroAmount } from "../erpAnalysis/ErpAnalysisModel";
import { SectionTitle } from "../erpAnalysis/ErpAnalysisPrimitives";
import { kindForPointer } from "../erpAnalysis/erpKindAggregation";
import { SeasonalityHistoryChart } from "../charts/SeasonalityHistoryChart";
import styles from "../erpAnalysis/ErpAnalysisTabs.module.css";

export function PointerDrawer({ pointer, kindKey }) {
  const kind = kindForPointer(pointer, kindKey);
  const meta = KIND_META[kindKey];
  const supplierLabel = (detail = {}) => detail.supplierName || detail.supplier || "";
  let seasonalityLabel = "—";
  if (kind.seasonalitySource === "series") seasonalityLabel = "Séries pipeline";
  else if (kind.seasonalitySource === "history") seasonalityLabel = "Historique";
  return (
    <div className={styles.drawer}>
      <div className={styles.metricGrid}>
        {[
          ["Réel à date", formatEuroAmount(kind.totalInPeriod)],
          ["Attendu à date", formatEuroAmount(kind.expectedToDate)],
          ["Projection cible", formatEuroAmount(kind.projectedAtTarget)],
          ["Projection fin d'exercice", formatEuroAmount(kind.projectedAtFiscalEnd)],
          ["Saisonnalité", seasonalityLabel],
        ].map(([label, value]) => (
          <div key={label} className={styles.metricCard}>
            <div className={styles.metricLabel}>{label}</div>
            <div className={styles.metricValue}>{value}</div>
          </div>
        ))}
      </div>
      <div className={`${styles.paceMessage} ${kind.paceStatus === "anormal" ? styles.paceMessageDanger : ""}`}>{kind.paceMessage}</div>
      <SectionTitle>Rythme mensuel — réel vs attendu</SectionTitle>
      <ActualVsExpectedChart monthly={kind.monthly} color={meta.color} emptyMessage={`Pas encore de ${meta.title.toLowerCase()} sur la période.`} />
      <SectionTitle>Saisonnalité historique (4 ans){(kind.historicalYearsUsed || []).length > 0 ? ` · années utilisées : ${kind.historicalYearsUsed.join(", ")}` : ""}</SectionTitle>
      <SeasonalityHistoryChart history={kind.history} monthly={kind.monthly} />
      {(pointer.topSuppliers || []).length > 0 && (
        <>
          <SectionTitle>Fournisseurs responsables</SectionTitle>
          <div className={styles.chipRow}>
            {pointer.topSuppliers.map((supplier) => (
              <span key={supplier.supplier} className={`${styles.dataChip} ${styles.supplierChip}`}>
                {supplier.supplier} · {Math.round(supplier.sharePct || 0)}% · E {fmt(supplier.engage)} · FEC {fmt(supplier.factureEnCours)} · L {fmt(supplier.liquide)}
              </span>
            ))}
          </div>
        </>
      )}
      {(kind.details || []).length > 0 && (
        <>
          <SectionTitle>{meta.docTitle}</SectionTitle>
          <div className={styles.chipRow}>
            {kind.details.map((detail) => (
              <span key={detail.id ?? `${detail.date}-${detail.amount}`} className={styles.dataChip}>
                {fmtFrDate(String(detail.date))} · {formatEuroAmount(detail.amount)}{supplierLabel(detail) ? ` · ${supplierLabel(detail)}` : ""}{detail.id ? ` · ${detail.id}` : ""}{detail.status ? ` · ${detail.status}` : ""}
              </span>
            ))}
          </div>
        </>
      )}
    </div>
  );
}
