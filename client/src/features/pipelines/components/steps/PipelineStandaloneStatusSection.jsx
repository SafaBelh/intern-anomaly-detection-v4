import { PIPELINE_ENABLED_CHECK_OPTIONS } from "@/constants/integrationWizard";
import { FieldLabel, Helper, SliderField, TagInput } from "../config/PipelineConfigFormUi";
import styles from "../config/PipelineConfigForm.module.css";

export function PipelineStandaloneStatusSection({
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
}) {
  return (
    <section className={styles.createSection}>
      <div className={styles.createSectionHeader}>
        <div>
          <h3>Statuts, contrôles et tolérances</h3>
          <p>Ces valeurs sont sauvegardées directement dans la configuration moteur.</p>
        </div>
      </div>
      <div className={styles.createGridTwo}>
        <div>
          <FieldLabel>Importer à partir du</FieldLabel>
          <input
            type="date"
            value={importStartDate}
            max={importEndDate || undefined}
            onChange={(event) => setImportStartDate(event.target.value)}
            className="input-field"
          />
          <Helper>Limite les documents importés selon leur date métier ; indépendant de la planification.</Helper>
        </div>
        <div>
          <FieldLabel>Importer jusqu'au</FieldLabel>
          <input
            type="date"
            value={importEndDate}
            min={importStartDate || undefined}
            onChange={(event) => setImportEndDate(event.target.value)}
            className="input-field"
          />
          <Helper>Limite les documents importés selon leur date métier ; indépendant de la planification.</Helper>
        </div>
      </div>
      <div className={styles.createGridTwo}>
        <div>
          <FieldLabel>CONTRÔLES ACTIVÉS</FieldLabel>
          <div className={styles.compactCheckGrid}>
            {PIPELINE_ENABLED_CHECK_OPTIONS.map((check) => (
              <label
                key={check.value}
                className={styles.compactCheckChip}
                data-checked={enabledChecks.includes(check.value)}
              >
                <input
                  type="checkbox"
                  checked={enabledChecks.includes(check.value)}
                  onChange={() => toggleEnabledCheck(check.value)}
                />
                {check.label}
              </label>
            ))}
          </div>
        </div>
      </div>
      <div className={styles.createGridTwo}>
        <div>
          <FieldLabel>STATUTS PROVISOIRES</FieldLabel>
          <TagInput
            value={provisionalStatuses}
            onChange={setProvisionalStatuses}
            placeholder="Ajouter un statut provisoire"
            accent="#d97706"
          />
        </div>
        <div>
          <FieldLabel>STATUTS FINAUX</FieldLabel>
          <TagInput
            value={finalStatuses}
            onChange={setFinalStatuses}
            placeholder="Ajouter un statut final"
            accent="#16a34a"
          />
        </div>
      </div>
      <div className={styles.createGridTwo}>
        <SliderField
          label="TOLÉRANCE MONTANT"
          value={tolPct}
          min={0}
          max={50}
          step={5}
          onChange={setTolPct}
          fmt={(value) => `${value}%`}
          hint="Écart montant accepté avant anomalie."
        />
        <SliderField
          label="TOLÉRANCE DATES"
          value={tolDays}
          min={1}
          max={60}
          step={1}
          onChange={setTolDays}
          fmt={(value) => `${value} j`}
          hint="Écart de date accepté avant anomalie."
        />
      </div>
    </section>
  );
}
