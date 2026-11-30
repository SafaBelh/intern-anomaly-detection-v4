import { CheckCircle2 } from "lucide-react";
import { WIZARD_STEPS } from "@/constants/integrationWizard";
import { INTEGRATION_COLORS } from "@/features/integrations/utils/theme";
import styles from "./ConnectorWizardModal.module.css";

export function ConnectorWizardSidebar({ step, progress, progressFillClass, goToStep }) {
  return (
    <div className={styles.sidebar}>
      <div className={styles.progressSection}>
        <div className={styles.progressHeader}>
          <span className={styles.progressLabel}>Progression</span>
          <span className={styles.progressValue}>{progress}%</span>
        </div>
        <div className={styles.progressTrack}>
          <div className={progressFillClass} />
        </div>
      </div>
      <div className={`scroll ${styles.stepList}`}>
        {WIZARD_STEPS.map((s, i) => {
          const n = i + 1, done = step > n, active = step === n;
          const { Icon: SIcon } = s;
          let stepIconClass = "";
          if (done) stepIconClass = styles.stepIconDone;
          else if (active) stepIconClass = styles.stepIconActive;
          const stepIconColor = active ? INTEGRATION_COLORS.red : INTEGRATION_COLORS.g400;
          const stepIcon = done
            ? <CheckCircle2 size={13} color={INTEGRATION_COLORS.success} />
            : <SIcon size={13} color={stepIconColor} />;
          return (
            <button key={n} type="button" onClick={() => goToStep(n)}
              className={`${styles.stepItem} ${active ? styles.stepItemActive : ""}`}>
              {active && <div className={styles.stepActiveMarker} />}
              <div className={`${styles.stepIconBox} ${stepIconClass}`}>
                {stepIcon}
              </div>
              <div className={styles.stepTextWrap}>
                <div className={`${styles.stepLabel} ${done ? styles.stepLabelDone : ""} ${active ? styles.stepLabelActive : ""}`}>{s.label}</div>
                <div className={`${styles.stepDesc} ${active ? styles.stepDescActive : ""}`}>{s.desc}</div>
              </div>
            </button>
          );
        })}
      </div>
    </div>
  );
}
