import { CalendarDays } from "lucide-react";
import { addDays } from "@/features/series/utils/seriesHelpers";
import { SectionTitle } from "@/features/series/components/seriesComponents";
import styles from "./SeriesDetailModal.module.css";

export function SeriesForecastGrid({ expectedInvoiceDays, monthlyMuMap, mu, tolerancePct, toleranceDays }) {
  return (
    <div className={styles.card}>
      <SectionTitle icon={<CalendarDays size={13} />}>
        Prévision 12 mois · ±{tolerancePct}% · ±{toleranceDays}j
      </SectionTitle>

      <div className={styles.forecastGrid}>
        {Array.from({ length: 12 }, (_, i) => {
          const base = new Date();
          base.setMonth(base.getMonth() + i + 1);
          const expectedDate = `${base.getFullYear()}-${String(base.getMonth() + 1).padStart(2, "0")}-${String(expectedInvoiceDays[i]).padStart(2, "0")}`;
          // Use the CALENDAR month of this forecast card, not the sequence
          // offset i — otherwise a November card showed April's μ.
          const calMonth = base.getMonth() + 1; // 1..12
          const predicted = monthlyMuMap[String(calMonth)] ?? monthlyMuMap[calMonth] ?? mu;
          const lower = predicted * (1 - tolerancePct / 100);
          const upper = predicted * (1 + tolerancePct / 100);

          return (
            <div
              key={i}
              className={styles.forecastCard}
            >
              <span className={styles.indexChip}>#{i + 1}</span>

              <div className={styles.forecastDate}>{expectedDate}</div>

              <div className={styles.forecastWindow}>
                {addDays(expectedDate, -toleranceDays)} → {addDays(expectedDate, toleranceDays)}
              </div>

              <div className={styles.forecastDivider} />

              <div className={styles.predictedAmount}>€{Math.round(predicted).toLocaleString("fr-FR")}</div>

              <div className={styles.rangeRow}>
                <span className={styles.rangeLower}>€{Math.round(lower).toLocaleString("fr-FR")}</span>
                <span className={styles.rangeDash}>–</span>
                <span className={styles.rangeUpper}>€{Math.round(upper).toLocaleString("fr-FR")}</span>
              </div>
            </div>
          );
        })}
      </div>
    </div>
  );
}
