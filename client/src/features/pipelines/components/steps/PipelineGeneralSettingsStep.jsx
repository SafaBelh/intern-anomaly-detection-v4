import { FieldLabel, Helper } from "../config/PipelineConfigFormUi";
import styles from "./PipelineGeneralSettingsStep.module.css";

const SCHEDULE_MODES = [
  { id: "MANUAL", label: "Manuel", desc: "À la demande" },
  { id: "CRON", label: "CRON", desc: "Planification cron" },
  { id: "POLLING", label: "Polling", desc: "Intervalle régulier" },
];

export function PipelineGeneralSettingsStep({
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
}) {
  return (
    <div className={styles.container}>
      <div className={styles.sectionHeader}>
        <h3 className={styles.generalTitle}>Informations Générales</h3>
        <p className={styles.sectionDescription}>Définissez le nom, la description et la planification de ce pipeline.</p>
      </div>
      <div>
        <FieldLabel>NOM DU PIPELINE</FieldLabel>
        <input value={name} onChange={(event) => setName(event.target.value)} className="input-field" placeholder="ex. Surveillance factures Acme 2024" />
      </div>
      {pipeline?.erpPartnerId && (
        <div>
          <FieldLabel>CONNEXION ERP ASSOCIÉE</FieldLabel>
          <div className={`input-field ${styles.erpField}`}>
            {availablePartners.find((partner) => partner.id === pipeline.erpPartnerId)?.name || pipeline.erpPartnerId}
          </div>
          <Helper>La liaison ERP est gérée depuis Integrations par l'administrateur.</Helper>
        </div>
      )}
      <div>
        <FieldLabel>DESCRIPTION</FieldLabel>
        <textarea value={desc} onChange={(event) => setDesc(event.target.value)} rows={2} className={`input-field ${styles.descriptionInput}`} placeholder="Décrivez ce que ce pipeline surveille…" />
      </div>
      <div className={`${styles.sectionHeader} ${styles.scheduleHeader}`}>
        <h3 className={styles.scheduleTitle}>Rythme &amp; Planification</h3>
        <p className={styles.sectionDescription}>Planifiez la fréquence d'exécution du pipeline.</p>
      </div>
      <div>
        <div className={styles.scheduleModeList}>
          {SCHEDULE_MODES.map((mode) => {
            const modeClassName = [styles.scheduleModeButton, scheduleMode === mode.id ? styles[`scheduleMode${mode.id}`] : ""].filter(Boolean).join(" ");
            return (
              <button key={mode.id} type="button" onClick={() => setScheduleMode(mode.id)} className={modeClassName}>
                {mode.label}
                <div className={styles.scheduleModeDescription}>{mode.desc}</div>
              </button>
            );
          })}
        </div>
        {scheduleMode === "CRON" && (
          <div>
            <FieldLabel>EXPRESSION CRON</FieldLabel>
            <input value={cronExpression} onChange={(event) => setCronExpression(event.target.value)} className={`input-field ${styles.scheduleInput}`} placeholder="0 0 2 * * ?" />
            <Helper>Syntaxe Quartz/Spring — ex: 0 0 2 * * ? = tous les jours à 2h00</Helper>
          </div>
        )}
        {scheduleMode === "POLLING" && (
          <div>
            <FieldLabel>INTERVALLE (MINUTES)</FieldLabel>
            <input type="number" value={intervalMinutes} onChange={(event) => setIntervalMinutes(event.target.value)} className={`input-field ${styles.scheduleInput} ${styles.intervalInput}`} placeholder="15" />
            <Helper>Fréquence des vérifications en arrière-plan</Helper>
          </div>
        )}
      </div>
      <div className={`${styles.sectionHeader} ${styles.scheduleHeader}`}>
        <h3 className={styles.scheduleTitle}>Fenêtre d'import</h3>
        <p className={styles.sectionDescription}>Limite les documents importés selon leur date métier ; indépendant de la planification.</p>
      </div>
      <div className={styles.dateGrid}>
        <div>
          <FieldLabel>Importer à partir du</FieldLabel>
          <input
            type="date"
            value={importStartDate}
            max={importEndDate || undefined}
            onChange={(event) => setImportStartDate(event.target.value)}
            className="input-field"
          />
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
        </div>
      </div>
    </div>
  );
}
