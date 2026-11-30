import { ArrowRight, Check, ChevronLeft, FileText } from "lucide-react";
import { COLORS } from "@/constants/colors";
import { PipelineAlgorithmSettingsStep } from "../steps/PipelineAlgorithmSettingsStep";
import { PipelineGeneralSettingsStep } from "../steps/PipelineGeneralSettingsStep";
import { PipelineSeriesTolerancePanel } from "../steps/PipelineSeriesTolerancePanel";
import styles from "./PipelineConfigForm.module.css";

const STEPS = [
  { stepNum: 1, title: "1. Général", desc: "Nom, description et planification" },
  { stepNum: 2, title: "2. Tolérances", desc: "MAD global et par série" },
];

export function PipelineConfigWizardView({
  wizardStep,
  setWizardStep,
  contentRef,
  pipeline,
  availablePartners,
  name,
  setName,
  desc,
  setDesc,
  scheduleMode,
  setScheduleMode,
  cronExpression,
  setCronExpression,
  intervalMinutes,
  setIntervalMinutes,
  importStartDate,
  setImportStartDate,
  importEndDate,
  setImportEndDate,
  tolPct,
  setTolPct,
  tolDays,
  setTolDays,
  kFactor,
  setKFactor,
  onCancel,
  onOpenSeries,
  formError,
  saving,
  canSubmit,
  handleCreate,
  goNext,
}) {
  return (
    <div className={styles.wizardShell}>
      <div className={styles.wizardBody}>
        <div className={styles.stepper}>
          {STEPS.map((step) => {
            const isPast = step.stepNum < wizardStep;
            const isCurrent = step.stepNum === wizardStep;
            let stepBadgeClass = styles.stepBadgeUpcoming;
            if (isPast) stepBadgeClass = styles.stepBadgePast;
            else if (isCurrent) stepBadgeClass = styles.stepBadgeCurrent;
            const checkColor = step.stepNum === 1 ? COLORS.grey500 : COLORS.success;
            return (
              <button
                type="button"
                key={step.stepNum}
                onClick={() => setWizardStep(step.stepNum)}
                className={`${styles.stepItem} ${isCurrent ? styles.stepItemCurrent : ""}`}
              >
                <div className={styles.stepHeader}>
                  <div className={`${styles.stepBadge} ${stepBadgeClass}`}>
                    {isPast ? (
                      <Check
                        size={10}
                        strokeWidth={3}
                        color={checkColor}
                      />
                    ) : (
                      step.stepNum
                    )}
                  </div>
                  <span className={`${styles.stepTitle} ${isCurrent ? styles.stepTitleCurrent : ""}`}>
                    {step.title}
                  </span>
                </div>
                <span className={styles.stepDesc}>{step.desc}</span>
              </button>
            );
          })}
        </div>

        <div ref={contentRef} className={styles.contentPanel}>
          {formError && <div className={styles.formError}>{formError}</div>}
          {wizardStep === 1 && (
            <PipelineGeneralSettingsStep
              pipeline={pipeline}
              availablePartners={availablePartners}
              name={name}
              setName={setName}
              desc={desc}
              setDesc={setDesc}
              scheduleMode={scheduleMode}
              setScheduleMode={setScheduleMode}
              cronExpression={cronExpression}
              setCronExpression={setCronExpression}
              intervalMinutes={intervalMinutes}
              setIntervalMinutes={setIntervalMinutes}
              importStartDate={importStartDate}
              setImportStartDate={setImportStartDate}
              importEndDate={importEndDate}
              setImportEndDate={setImportEndDate}
            />
          )}

          {wizardStep === 2 && (
            <>
              <PipelineAlgorithmSettingsStep
                tolPct={tolPct}
                setTolPct={setTolPct}
                tolDays={tolDays}
                setTolDays={setTolDays}
                kFactor={kFactor}
                setKFactor={setKFactor}
              />
              <PipelineSeriesTolerancePanel
                pipelineId={pipeline?.id}
                tenantId={pipeline?.tenantId}
                defaultTolerancePct={tolPct}
                defaultToleranceDays={tolDays}
              />
            </>
          )}
        </div>
      </div>

      <div className={styles.footer}>
        <div className={styles.footerGroup}>
          {wizardStep === 1 ? (
            <button type="button" onClick={onCancel} className={["btn-ghost", styles.footerGhostButton].join(" ")}>
              Annuler
            </button>
          ) : (
            <button
              type="button"
              onClick={() => setWizardStep((step) => step - 1)}
              className={["btn-ghost", styles.footerBackButton].join(" ")}
            >
              <ChevronLeft size={14} /> Précédent
            </button>
          )}
          {onOpenSeries && (
            <button
              type="button"
              onClick={onOpenSeries}
              className={["btn-ghost", styles.seriesButton].join(" ")}
            >
              <FileText size={13} color={COLORS.grey500} /> Config séries
            </button>
          )}
        </div>
        <div className={styles.footerGroupRight}>
          {!canSubmit && name.trim().length < 2 && (
            <span className={styles.requiredHint}>Nom requis (min. 2 caractères)</span>
          )}
          {wizardStep < STEPS.length ? (
            <button
              type="button"
              onClick={goNext}
              disabled={wizardStep === 1 && name.trim().length < 2}
              className={["btn-primary", styles.primaryFooterButton].join(" ")}
            >
              Suivant <ArrowRight size={14} color="#fff" className={styles.nextIcon} />
            </button>
          ) : (
            <button
              type="button"
              onClick={handleCreate}
              disabled={!canSubmit}
              className={["btn-primary", styles.primaryFooterButton].join(" ")}
            >
              <Check size={14} color="#fff" />
              {saving ? "Sauvegarde..." : "Sauvegarder"}
            </button>
          )}
        </div>
      </div>
    </div>
  );
}
