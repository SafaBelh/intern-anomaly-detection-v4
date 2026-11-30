import { AlertCircle, AlertTriangle, CheckCircle2 } from "lucide-react";
import { cx } from "./integrationAssistantCss";
import styles from "./IntegrationAssistant.module.css";

export function ValidationReport({ result }) {
  if (!result) return null;
  const { errors = [], warnings = [], missing = [] } = result;
  const renderSection = (items, tone, Icon, label) => {
    if (!items.length) return null;
    const shown = items.slice(0, 8);
    return (
      <div className={styles.validationSection}>
        <div className={cx(styles.validationSectionTitle, tone)}>
          <Icon size={12} /> {label} ({items.length})
        </div>
        <div className={styles.validationItems}>
          {shown.map((item) => (
            <div key={`${item.path}-${item.message}`} className={cx(styles.validationItem, tone)}>
              <span className={cx("mono", styles.validationPath)}>{item.path}</span>
              <span className={styles.validationSep}> · </span>
              {item.message}
            </div>
          ))}
          {items.length > shown.length && (
            <div className={styles.validationMore}>+{items.length - shown.length} autre(s)…</div>
          )}
        </div>
      </div>
    );
  };
  return (
    <div>
      <div className={cx(styles.validationStatus, result.ok ? styles.validationOk : styles.validationError)}>
        {result.ok ? <CheckCircle2 size={14} /> : <AlertCircle size={14} />}
        {result.ok ? "Validation réussie" : "Validation échouée"}
      </div>
      {renderSection(errors, styles.validationError, AlertCircle, "Erreurs")}
      {renderSection(missing, styles.validationWarn, AlertTriangle, "Champs manquants")}
      {renderSection(warnings, styles.validationWarn, AlertTriangle, "Avertissements")}
    </div>
  );
}
