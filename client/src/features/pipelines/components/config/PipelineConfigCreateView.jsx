import { Check, Trash2, Upload } from "lucide-react";
import { FieldLabel } from "./PipelineConfigFormUi";
import { STANDALONE_RECORD_TYPES } from "./PipelineConfigFormHelpers";
import { PipelineStandaloneScheduleSection } from "../steps/PipelineStandaloneScheduleSection";
import { PipelineStandaloneSourceSection } from "../steps/PipelineStandaloneSourceSection";
import { PipelineStandaloneStatusSection } from "../steps/PipelineStandaloneStatusSection";
import styles from "./PipelineConfigForm.module.css";

export function PipelineConfigCreateView({
  contentRef,
  formError,
  creationTenantId,
  name,
  setName,
  recordType,
  setRecordType,
  desc,
  setDesc,
  source,
  importStartDate,
  setImportStartDate,
  importEndDate,
  setImportEndDate,
  enabledChecks,
  toggleEnabledCheck,
  provisionalStatuses,
  setProvisionalStatuses,
  finalStatuses,
  setFinalStatuses,
  tolPct,
  setTolPct,
  tolDays,
  setTolDays,
  scheduleMode,
  setScheduleMode,
  cronExpression,
  setCronExpression,
  intervalMinutes,
  setIntervalMinutes,
  onCancel,
  onDelete,
  onRequestImport,
  saving,
  canSubmit,
  handleCreate,
}) {
  return (
    <div className={styles.compactCreateShell}>
      <div ref={contentRef} className={styles.compactCreateBody}>
        {formError && <div className={styles.formError}>{formError}</div>}

        <section className={styles.createSection}>
          <div className={styles.createSectionHeader}>
            <div>
              <h3>Pipeline standalone</h3>
              <p>Configurez la source, le mapping, les séries et les tolérances avant sauvegarde.</p>
            </div>
            <div style={{ display: "flex", alignItems: "center", gap: 8 }}>
              {onRequestImport && (
                <button type="button" className="btn-ghost" onClick={onRequestImport} title="Pré-remplir ce formulaire depuis un JSON">
                  <Upload size={13} /> Importer un JSON
                </button>
              )}
              {creationTenantId && <span className={styles.tenantChip}>Tenant courant</span>}
            </div>
          </div>
          {!creationTenantId && (
            <div className={styles.formWarning}>
              Sélectionnez un tenant dans la page Pipelines avant de créer un pipeline standalone.
            </div>
          )}
          <div className={styles.createGridTwo}>
            <div>
              <FieldLabel>NOM DU PIPELINE</FieldLabel>
              <input
                value={name}
                onChange={(event) => setName(event.target.value)}
                className="input-field"
                placeholder="ex. Factures fournisseurs ASKGO"
              />
            </div>
            <div>
              <FieldLabel>TYPE D'ENREGISTREMENT</FieldLabel>
              <select
                value={recordType}
                onChange={(event) => setRecordType(event.target.value)}
                className="input-field"
              >
                {STANDALONE_RECORD_TYPES.map((option) => (
                  <option key={option.value} value={option.value}>
                    {option.label}
                  </option>
                ))}
              </select>
            </div>
          </div>
          <div>
            <FieldLabel>DESCRIPTION</FieldLabel>
            <textarea
              value={desc}
              onChange={(event) => setDesc(event.target.value)}
              rows={2}
              className={`input-field ${styles.compactTextarea}`}
              placeholder="Périmètre métier, source, contrôles attendus..."
            />
          </div>
        </section>

        <PipelineStandaloneSourceSection {...source.standaloneSourceProps} />
        <PipelineStandaloneStatusSection
          importStartDate={importStartDate}
          setImportStartDate={setImportStartDate}
          importEndDate={importEndDate}
          setImportEndDate={setImportEndDate}
          enabledChecks={enabledChecks}
          toggleEnabledCheck={toggleEnabledCheck}
          provisionalStatuses={provisionalStatuses}
          setProvisionalStatuses={setProvisionalStatuses}
          finalStatuses={finalStatuses}
          setFinalStatuses={setFinalStatuses}
          tolPct={tolPct}
          setTolPct={setTolPct}
          tolDays={tolDays}
          setTolDays={setTolDays}
        />
        <PipelineStandaloneScheduleSection
          scheduleMode={scheduleMode}
          setScheduleMode={setScheduleMode}
          cronExpression={cronExpression}
          setCronExpression={setCronExpression}
          intervalMinutes={intervalMinutes}
          setIntervalMinutes={setIntervalMinutes}
        />
      </div>

      <div className={styles.footer}>
        <div className={styles.footerGroup}>
          <button
            type="button"
            onClick={onCancel}
            className={["btn-ghost", styles.footerGhostButton].join(" ")}
            disabled={saving}
          >
            Annuler
          </button>
          {onDelete && (
            <button
              type="button"
              onClick={onDelete}
              className={["btn-ghost", styles.footerGhostButton].join(" ")}
              disabled={saving}
              style={{ color: "#D94F3D" }}
              title="Supprimer ce pipeline"
            >
              <Trash2 size={14} /> Supprimer
            </button>
          )}
        </div>
        <div className={styles.footerGroupRight}>
          {!canSubmit && name.trim().length < 2 && (
            <span className={styles.requiredHint}>Nom requis (min. 2 caractères)</span>
          )}
          <button
            type="button"
            onClick={handleCreate}
            disabled={!canSubmit}
            className={["btn-primary", styles.primaryFooterButton].join(" ")}
          >
            <Check size={14} color="#fff" />
            {saving ? "Création..." : "Créer le pipeline"}
          </button>
        </div>
      </div>
    </div>
  );
}
