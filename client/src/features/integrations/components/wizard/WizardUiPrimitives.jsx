// Small presentational building blocks for the IntegrationsView connector wizard.
// Stateless (or trivially stateful) and styled via the wizard's global CSS classes;
// extracted so the view file holds flow logic, not low-level markup.

import { useState } from "react";
import { ChevronDown } from "lucide-react";
import { INTEGRATION_COLORS } from "@/features/integrations/utils/theme";
import styles from "./WizardUiPrimitives.module.css";

export function Toggle({ checked, onChange, label = "Activer ou désactiver" }) {
  return (
    <label className="toggle">
      <span className="sr-only">{label}</span>
      <input type="checkbox" checked={checked} onChange={e => onChange(e.target.checked)} />
      <div className="toggle-track" />
      <div className="toggle-thumb" />
    </label>
  );
}

export function InfoBox({ color = INTEGRATION_COLORS.info, children }) {
  let variant = styles.infoBoxInfo;
  if (color === INTEGRATION_COLORS.red) variant = styles.infoBoxError;
  else if (color === INTEGRATION_COLORS.success) variant = styles.infoBoxSuccess;
  return (
    <div className={`${styles.infoBox} ${variant}`}>
      <p className={styles.infoBoxText}>{children}</p>
    </div>
  );
}

export function SectionAccordion({ icon, title, subtitle, children, defaultOpen = true }) {
  const [open, setOpen] = useState(defaultOpen);
  return (
    <div className="section">
      <button type="button" className="section-hdr" aria-expanded={open} onClick={() => setOpen(p => !p)}>
        {icon && <div className={styles.sectionIcon}>{icon}</div>}
        <div className={styles.sectionTitleWrap}>
          <div className={styles.sectionTitle}>{title}</div>
          {subtitle && <div className={styles.sectionSubtitle}>{subtitle}</div>}
        </div>
        <span className={`${styles.chevron} ${open ? styles.chevronOpen : styles.chevronClosed}`}>
          <ChevronDown size={14} />
        </span>
      </button>
      {open && <div className="section-body">{children}</div>}
    </div>
  );
}
