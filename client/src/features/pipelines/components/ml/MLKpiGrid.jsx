import { COLORS } from "@/constants/colors";
import { Icon } from "@/shared/ui/Icon";
import { formatCompactEuro } from "@/utils/formatters";
import { cssVars } from "./MLContentUtils";
import styles from "./MLContent.module.css";

export function MLKpiGrid({ model }) {
  const cards = [
    {
      iconName: "fileText",
      label: model.docNoun,
      val: model.stats.totalInvoices.toLocaleString("fr-FR"),
      sub: `${formatCompactEuro(Math.round(model.totalAmt))} total`,
      color: COLORS.info,
    },
    {
      iconName: "triangle",
      label: "Anomalies",
      val: model.stats.anomalies,
      sub: `${(model.stats.anomalyRate * 100).toFixed(1)}% du volume`,
      color: COLORS.red,
    },
    {
      iconName: "bolt",
      label: "Montant suspect",
      val: formatCompactEuro(Math.round(model.anomalyAmt)),
      sub: `${((model.anomalyAmt / Math.max(1, model.totalAmt)) * 100).toFixed(1)}% du total`,
      color: COLORS.warning,
    },
    {
      iconName: "gear",
      label: `Minimum ${model.docNounLower}`,
      val: Math.max(3, Math.round(model.stats.kFactor)).toLocaleString("fr-FR"),
      sub: `Tolérance ${model.p?.tolerancePct ?? 10}%`,
      color: COLORS.purple,
    },
    {
      iconName: "chart",
      label: "Séries actives",
      val: model.wsSeries.length || "—",
      sub: `${model.wsTop5.length} groupes`,
      color: COLORS.teal,
    },
  ];

  return (
    <div className={styles.kpiGrid}>
      {cards.map((card, i) => (
        <div
          key={card.label}
          className={`glass-card-sm fade-up-${Math.min(3, i)} ${styles.kpiCard}`}
          {...cssVars({ "--kpi-color": card.color, "--kpi-icon-bg": `${card.color}14` })}
        >
          <div className={styles.kpiIcon}><Icon name={card.iconName} size={16} color={card.color} /></div>
          <div className={styles.kpiValue}>{card.val}</div>
          <div className={styles.kpiLabel}>{card.label}</div>
          <div className={styles.kpiSub}>{card.sub}</div>
        </div>
      ))}
    </div>
  );
}
