import { FieldLabel } from "../config/PipelineConfigFormUi";
import styles from "../config/PipelineConfigForm.module.css";

const SCHEDULE_MODES = [
  { id: "MANUAL", label: "Manuel", desc: "à la demande" },
  { id: "CRON", label: "CRON", desc: "horaire précis" },
  { id: "POLLING", label: "Polling", desc: "toutes les N minutes" },
];

export function PipelineStandaloneScheduleSection({
  scheduleMode,
  setScheduleMode,
  cronExpression,
  setCronExpression,
  intervalMinutes,
  setIntervalMinutes,
}) {
  return (
    <section className={styles.createSection}>
      <div className={styles.createSectionHeader}>
        <div>
          <h3>Planification</h3>
          <p>Le pipeline est sauvegardé, puis exécutable depuis la liste.</p>
        </div>
      </div>
      <div className={styles.scheduleModeListCompact}>
        {SCHEDULE_MODES.map((mode) => (
          <button
            key={mode.id}
            type="button"
            onClick={() => setScheduleMode(mode.id)}
            className={styles.scheduleModeButtonCompact}
            data-selected={scheduleMode === mode.id}
          >
            <strong>{mode.label}</strong>
            <span>{mode.desc}</span>
          </button>
        ))}
      </div>
      {scheduleMode === "CRON" && (
        <div>
          <FieldLabel>EXPRESSION CRON</FieldLabel>
          <input
            value={cronExpression}
            onChange={(event) => setCronExpression(event.target.value)}
            className="input-field"
            placeholder="0 0 2 * * ?"
          />
        </div>
      )}
      {scheduleMode === "POLLING" && (
        <div>
          <FieldLabel>INTERVALLE (MINUTES)</FieldLabel>
          <input
            type="number"
            min="1"
            value={intervalMinutes}
            onChange={(event) => setIntervalMinutes(event.target.value)}
            className="input-field"
            placeholder="15"
          />
        </div>
      )}
    </section>
  );
}
