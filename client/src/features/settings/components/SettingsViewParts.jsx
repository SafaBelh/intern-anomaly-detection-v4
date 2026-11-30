import { COLORS } from "@/constants/colors";
import { Icon } from "@/shared/ui/Icon";
import { applyVars, stringifyDetail } from "./settingsViewUtils";
import styles from "../pages/SettingsView.module.css";

export function Card({ children }) {
  return <div className={styles.card}>{children}</div>;
}

export function SectionHeader({ icon, title, accent = COLORS.red }) {
  return (
    <div className={styles.sectionHeader}>
      <div
        className={styles.sectionHeaderIcon}
        ref={(node) => applyVars(node, { "--accent-bg": `${accent}12` })}
      >
        <Icon name={icon} size={15} color={accent} />
      </div>
      <h2 className={styles.sectionHeaderTitle}>{title}</h2>
    </div>
  );
}

export function Toggle({ value, onChange }) {
  return (
    <button
      type="button"
      onClick={() => onChange(!value)}
      className={`${styles.toggle} ${value ? styles.toggleOn : styles.toggleOff}`}
    >
      <span className={styles.toggleKnob} />
    </button>
  );
}

export function Row({ label, description, right, last = false }) {
  return (
    <div className={`${styles.row} ${last ? styles.rowLast : ""}`}>
      <div className={styles.rowTextWrap}>
        <div className={styles.rowLabel}>{label}</div>
        {description && <div className={styles.rowDesc}>{description}</div>}
      </div>
      <div className={styles.rowRight}>{right}</div>
    </div>
  );
}

export function Field({ label, value, mono = false, last = false }) {
  return (
    <div className={`${styles.field} ${last ? styles.fieldLast : ""}`}>
      <span className={styles.fieldLabel}>{label}</span>
      <span className={`${styles.fieldValue} ${mono ? styles.fieldValueMono : ""}`}>
        {value || "-"}
      </span>
    </div>
  );
}

export function StatGrid({ items }) {
  return (
    <div className={styles.statGrid}>
      {items.map((item) => (
        <div key={item.label} className={styles.statGridItem}>
          <div className={styles.statGridValue}>{item.value}</div>
          <div className={styles.statGridLabel}>{item.label}</div>
        </div>
      ))}
    </div>
  );
}

export function Select({ value, onChange, options }) {
  return (
    <select value={value} onChange={(e) => onChange(e.target.value)} className={`input-field ${styles.select}`}>
      {options.map((option) => (
        <option key={option[0]} value={option[0]}>
          {option[1]}
        </option>
      ))}
    </select>
  );
}

export function StaticDataReportTable({ table }) {
  return (
    <details className={styles.reportDetails}>
      <summary className={styles.reportSummary}>
        <div>
          <div className={styles.reportTableLabel}>{table.label}</div>
          <div className={styles.reportTableSection}>{table.section}</div>
        </div>
        <div className={styles.reportRowCount}>{table.rowCount.toLocaleString("fr-FR")} lignes</div>
        <div className={styles.reportDescription}>{table.description}</div>
      </summary>
      <div className={styles.reportBody}>
        <div className={styles.reportColumnTags}>
          {table.columns.map((column) => (
            <span key={column} className={styles.reportColumnTag}>
              {column}
            </span>
          ))}
        </div>
        <div className={styles.reportTableWrap}>
          <table className={styles.reportTable}>
            <thead>
              <tr className={styles.reportTheadRow}>
                <th className={styles.reportThHash}>#</th>
                {table.columns.map((column) => (
                  <th key={column} className={styles.reportThMono}>
                    {column}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {table.rows.map((row, rowIndex) => (
                <tr key={`${table.id}-${rowIndex}`} className={styles.reportTr}>
                  <td className={styles.reportTdIndex}>{rowIndex + 1}</td>
                  {table.columns.map((column) => (
                    <td key={column} className={styles.reportTdValue}>
                      {stringifyDetail(row[column])}
                    </td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </details>
  );
}
