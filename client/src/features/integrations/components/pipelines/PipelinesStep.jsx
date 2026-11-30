
// "Pipelines" wizard step (contract-adapter workbench): each pipeline is one read-only SELECT
// pasted AS-IS (no alias contract, no CASE, no defensive filters), executed against the source,
// and the contract is applied by clicking — roles on the result grid (clé/date/montant/statut/
// tenant), status values bucketed Provisoire/Final/Rejeté, dimensions labeled and picked for
// série/pointeur. Kept: record type, enabled checks, tolerances and schedule.

import { useCallback, useMemo, useState } from "react";
import { Clock, Database, Plus, Settings2, X } from "lucide-react";
import {
  CUSTOM_PIPELINE_COLORS,
  DEFAULT_PIPELINE_ENABLED_CHECKS,
  PIPELINE_DEFS,
  PIPELINE_ENABLED_CHECK_OPTIONS,
  PIPELINE_RECORD_TYPE_OPTIONS,
  defaultRecordTypeForPipeline,
  normalizePipelineEnabledChecks,
  normalizePipelineRecordType,
} from "@/constants/integrationWizard";
import { INTEGRATION_COLORS } from "@/features/integrations/utils/theme";
import {
  Toggle,
  InfoBox,
  SectionAccordion,
} from "@/features/integrations/components/wizard/WizardUiPrimitives";
import { AdapterSqlWorkbench } from "@/features/integrations/components/adapter/AdapterSqlWorkbench";
import {
  buildDocumentTemplateFields,
  hydrateAdapterState,
} from "@/features/integrations/model/adapterWorkbenchModel";
import { getPipelineTheme, SQL_PLACEHOLDER } from "./pipelinesStepUtils";
import styles from "./PipelinesStep.module.css";

const cx = (...classes) => classes.filter(Boolean).join(" ");

/* ─── PIPELINES STEP (contract SQL adapter) ──────── */
export function PipelinesStep({ data, setData }) {
  const pipelines = useMemo(() => data.pipelines || {}, [data.pipelines]);
  const customPipelines = data.customPipelines || [];
  const [activeTab, setActiveTab] = useState("facture");
  const [newPipelineName, setNewPipelineName] = useState("");
  const [showAddPipeline, setShowAddPipeline] = useState(false);

  const addCustomPipeline = () => {
    if (!newPipelineName.trim()) return;
    const id = `custom_${Date.now()}`;
    const colorIdx = customPipelines.length % CUSTOM_PIPELINE_COLORS.length;
    setData({
      ...data,
      customPipelines: [
        ...customPipelines,
        { id, label: newPipelineName.trim(), color: CUSTOM_PIPELINE_COLORS[colorIdx] },
      ],
    });
    setNewPipelineName("");
    setShowAddPipeline(false);
    setActiveTab(id);
  };
  const removeCustomPipeline = (id) => {
    const next = customPipelines.filter((cp) => cp.id !== id);
    const nextPipelines = { ...pipelines };
    delete nextPipelines[id];
    setData({ ...data, customPipelines: next, pipelines: nextPipelines });
    setActiveTab("facture");
  };
  const setPipeline = useCallback(
    (k, v) => setData({ ...data, pipelines: { ...pipelines, [k]: v } }),
    [data, pipelines, setData],
  );
  const isBuiltin = activeTab === "facture" || activeTab === "commande";
  const builtinDef = isBuiltin ? PIPELINE_DEFS[activeTab] : null;
  const customDef = isBuiltin ? null : customPipelines.find((cp) => cp.id === activeTab);
  const plColor = builtinDef?.color || customDef?.color || INTEGRATION_COLORS.g400;
  const pipelineTheme = getPipelineTheme(plColor);
  const plLabel = builtinDef?.label || customDef?.label || activeTab;
  const PlIcon = builtinDef?.Icon || Settings2;
  const defaultPipeline = useMemo(
    () => ({
      enabled: true,
      recordType: defaultRecordTypeForPipeline(activeTab, isBuiltin ? "INVOICE" : "OTHER"),
      enabledChecks: [...DEFAULT_PIPELINE_ENABLED_CHECKS],
      adapterSql: "",
      tenantColumn: "",
      groupByCols: [],
      budgetAxisCols: [],
      tolerancePct: 10,
      toleranceDays: 10,
      importStartDate: "",
      importEndDate: "",
    }),
    [activeTab, isBuiltin],
  );
  const pl = useMemo(
    () => ({ ...defaultPipeline, ...pipelines[activeTab] }),
    [activeTab, defaultPipeline, pipelines],
  );
  const setPl = useCallback((val) => setPipeline(activeTab, val), [activeTab, setPipeline]);
  const recordType = normalizePipelineRecordType(
    pl.recordType,
    activeTab,
    isBuiltin ? "INVOICE" : "OTHER",
  );
  const enabledChecks = normalizePipelineEnabledChecks(pl.enabledChecks);
  const dateWindowInvalid = pl.importStartDate && pl.importEndDate && pl.importStartDate > pl.importEndDate;
  const toggleEnabledCheck = (check) => {
    const next = enabledChecks.includes(check)
      ? enabledChecks.filter((item) => item !== check)
      : DEFAULT_PIPELINE_ENABLED_CHECKS.filter(
          (item) => item === check || enabledChecks.includes(item),
        );
    setPl({ ...pl, enabledChecks: next });
  };

  // Workbench state (SQL + roles + buckets + labels + picks) lives on the pipeline
  // object; every change also re-derives the backend template fields (sourceKeyColumn,
  // fieldMappings, status lists, extraFields…) with the REAL column names.
  const adapterState = useMemo(() => hydrateAdapterState(pl), [pl]);
  const onAdapterState = useCallback(
    (next) => setPl({ ...pl, ...next, ...buildDocumentTemplateFields(next) }),
    [pl, setPl],
  );

  return (
    <div className={styles.pipelineRoot} data-theme={pipelineTheme}>
      <InfoBox color={INTEGRATION_COLORS.info}>
        Chaque pipeline lit une seule requête SELECT (adaptateur de contrat) — plus de mapping
        manuel : le statut et les dimensions sont exprimés dans le SQL.
      </InfoBox>
      <div className={styles.tabBar}>
        {["facture", "commande"].map((key) => {
          const def = PIPELINE_DEFS[key],
            Icon = def.Icon;
          return (
            <button
              key={key}
              onClick={() => setActiveTab(key)}
              className={styles.tabButton}
              data-theme={getPipelineTheme(def.color)}
              data-selected={activeTab === key}
            >
              <Icon size={13} /> {def.label}
            </button>
          );
        })}
        {customPipelines.map((cp) => (
          <div
            key={cp.id}
            className={styles.customTab}
            data-theme={getPipelineTheme(cp.color)}
            data-selected={activeTab === cp.id}
          >
            <button
              onClick={() => setActiveTab(cp.id)}
              className={cx(styles.tabButton, styles.customTabMain)}
            >
              <Settings2 size={13} /> {cp.label}
            </button>
            <button onClick={() => removeCustomPipeline(cp.id)} className={styles.customTabRemove}>
              <X size={11} />
            </button>
          </div>
        ))}
        {showAddPipeline ? (
          <div className={styles.addPipelineForm}>
            <input
              value={newPipelineName}
              onChange={(e) => setNewPipelineName(e.target.value)}
              onKeyDown={(e) => e.key === "Enter" && addCustomPipeline()}
              autoFocus
              className={cx("input", styles.pipelineNameInput)}
              placeholder="Nom du pipeline…"
            />
            <button
              className={cx("btn btn-primary", styles.createPipelineButton)}
              onClick={addCustomPipeline}
              disabled={!newPipelineName.trim()}
            >
              Créer
            </button>
            <button onClick={() => setShowAddPipeline(false)} className={styles.iconButtonMuted}>
              <X size={13} />
            </button>
          </div>
        ) : (
          <button onClick={() => setShowAddPipeline(true)} className={styles.addPipelineButton}>
            <Plus size={12} /> Nouveau pipeline
          </button>
        )}
      </div>

      <div className={styles.pipelineHeader}>
        <div className={styles.pipelineIcon}>
          <PlIcon size={16} color={plColor} />
        </div>
        <div className={styles.grow}>
          <div className={styles.pipelineTitle}>Pipeline {plLabel}</div>
        </div>
        <Toggle checked={pl.enabled !== false} onChange={(v) => setPl({ ...pl, enabled: v })} label={`Activer le pipeline ${plLabel}`} />
      </div>

      {pl.enabled !== false && (
        <>
          <div className={styles.pipelineOptions}>
            <label className={styles.optionField}>
              <span className={styles.optionLabel}>Type d'enregistrement</span>
              <span className={styles.optionHint}>Préféré au type legacy du pipeline.</span>
              <select
                className={cx("select", styles.recordTypeSelect)}
                value={recordType}
                onChange={(event) => setPl({ ...pl, recordType: event.target.value })}
              >
                {PIPELINE_RECORD_TYPE_OPTIONS.map((option) => (
                  <option key={option.value} value={option.value}>
                    {option.label} · {option.value}
                  </option>
                ))}
              </select>
            </label>
            <div className={styles.optionField}>
              <span className={styles.optionLabel}>Contrôles activés</span>
              <span className={styles.optionHint}>
                Transmis au DTO PipelineConfigDTO.enabledChecks.
              </span>
              <div className={styles.checkGrid}>
                {PIPELINE_ENABLED_CHECK_OPTIONS.map((check) => (
                  <label
                    key={check.value}
                    className={styles.checkChip}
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

          {/* ── Contract SQL workbench: paste → run → assign roles by clicking the grid ── */}
          <SectionAccordion
            icon={<Database size={13} color={INTEGRATION_COLORS.red} />}
            title="Requête SQL de l'adaptateur"
            subtitle="Collez la requête telle quelle, exécutez, puis cliquez sur les colonnes pour leur donner un rôle."
          >
            <div className={styles.sectionStack}>
              <InfoBox color={INTEGRATION_COLORS.info}>
                <b>1.</b> Collez votre SELECT (aucun alias imposé, pas de CASE, pas de filtre) ·{" "}
                <b>2.</b> Exécutez · <b>3.</b> Cliquez sur chaque colonne du résultat : clé, date,
                montant, statut — tout le reste devient une dimension · <b>4.</b> Classez les
                statuts réels en Provisoire / Final / Rejeté. Le moteur applique autour : filtre
                tenant, curseur incrémental, filtre de statut (lecture seule).
              </InfoBox>
              {/* key: remount per pipeline tab — the workbench's local run state (grid rows,
                  analysed status values) must never bleed from facture into commande. */}
              <AdapterSqlWorkbench
                key={activeTab}
                mode="document"
                connection={data}
                state={adapterState}
                onState={onAdapterState}
                sqlPlaceholder={SQL_PLACEHOLDER}
              />
            </div>
          </SectionAccordion>

          <SectionAccordion
            icon={<Settings2 size={13} color={plColor} />}
            title="Tolérances d'anomalies"
            subtitle="Appliquées aux pipelines créés depuis ce template"
          >
            <div className={styles.toleranceGrid}>
              <label className={styles.toleranceField}>
                <span className={styles.optionLabel}>Tolérance montant</span>
                <strong>{Number(pl.tolerancePct ?? 10)}%</strong>
                <input
                  type="range"
                  min="0"
                  max="50"
                  step="5"
                  value={Number(pl.tolerancePct ?? 10)}
                  onChange={(e) => setPl({ ...pl, tolerancePct: Number(e.target.value) })}
                  className={styles.toleranceRange}
                />
              </label>
              <label className={styles.toleranceField}>
                <span className={styles.optionLabel}>Tolérance dates</span>
                <strong>{Number(pl.toleranceDays ?? 10)} j</strong>
                <input
                  type="range"
                  min="1"
                  max="60"
                  step="1"
                  value={Number(pl.toleranceDays ?? 10)}
                  onChange={(e) => setPl({ ...pl, toleranceDays: Number(e.target.value) })}
                  className={styles.toleranceRange}
                />
              </label>
            </div>
          </SectionAccordion>

          <SectionAccordion
            icon={<Clock size={13} color={plColor} />}
            title="Rythme d'exécution"
            subtitle="Appliqué automatiquement aux pipelines créés à l'activation des tenants"
          >
            <div className={styles.sectionStack}>
              <div className={styles.dateWindowGrid}>
                <label className={styles.dateWindowField}>
                  <span className={styles.optionLabel}>Importer à partir du</span>
                  <span className={styles.optionHint}>Limite les documents importés selon leur date métier ; indépendant de la planification.</span>
                  <input
                    type="date"
                    className={cx("input", styles.dateInput)}
                    value={pl.importStartDate || ""}
                    max={pl.importEndDate || undefined}
                    onChange={(event) => setPl({ ...pl, importStartDate: event.target.value })}
                  />
                </label>
                <label className={styles.dateWindowField}>
                  <span className={styles.optionLabel}>Importer jusqu'au</span>
                  <span className={styles.optionHint}>Limite les documents importés selon leur date métier ; indépendant de la planification.</span>
                  <input
                    type="date"
                    className={cx("input", styles.dateInput)}
                    value={pl.importEndDate || ""}
                    min={pl.importStartDate || undefined}
                    onChange={(event) => setPl({ ...pl, importEndDate: event.target.value })}
                  />
                </label>
              </div>
              {dateWindowInvalid && (
                <div className={styles.dateWindowError}>La date de début d'import doit être antérieure ou égale à la date de fin.</div>
              )}
              <div className={styles.scheduleGrid}>
                {[
                  { id: "MANUAL", label: "Manuel", hint: "exécution à la demande" },
                  { id: "CRON", label: "CRON", hint: "planification précise" },
                  { id: "POLLING", label: "Intervalle", hint: "toutes les N minutes" },
                ].map((m) => {
                  const selected = (pl.schedule?.mode || "MANUAL") === m.id;
                  return (
                    <button
                      key={m.id}
                      type="button"
                      onClick={() =>
                        setPl({ ...pl, schedule: { ...pl.schedule, mode: m.id } })
                      }
                      className={styles.scheduleButton}
                      data-selected={selected}
                    >
                      <div className={styles.scheduleLabel}>{m.label}</div>
                      <div className={styles.scheduleHint}>{m.hint}</div>
                    </button>
                  );
                })}
              </div>
              {pl.schedule?.mode === "CRON" && (
                <div>
                  <label className="label" htmlFor="pipeline-cron-expression">Expression CRON (Spring, 6 champs)</label>
                  <input
                    id="pipeline-cron-expression"
                    className={cx("input mono", styles.cronInput)}
                    value={pl.schedule?.cron || ""}
                    onChange={(e) =>
                      setPl({ ...pl, schedule: { ...pl.schedule, cron: e.target.value } })
                    }
                    placeholder="0 0 2 * * *"
                  />
                  <div className={styles.cronHint}>
                    ex: «0 0 2 * * *» = chaque jour à 02:00 · «0 0 6 * * MON» = lundi 06:00
                  </div>
                </div>
              )}
              {pl.schedule?.mode === "POLLING" && (
                <div>
                  <label className="label" htmlFor="pipeline-polling-interval">Intervalle (minutes)</label>
                  <input
                    id="pipeline-polling-interval"
                    className={cx("input mono", styles.intervalInput)}
                    type="number"
                    min="1"
                    value={pl.schedule?.intervalMinutes || ""}
                    onChange={(e) =>
                      setPl({
                        ...pl,
                        schedule: {
                          ...pl.schedule,
                          intervalMinutes: Number.parseInt(e.target.value, 10) || null,
                        },
                      })
                    }
                    placeholder="60"
                  />
                </div>
              )}
              {(!pl.schedule?.mode || pl.schedule?.mode === "MANUAL") && (
                <div className={styles.manualHint}>
                  Les pipelines créés depuis ce template ne s'exécuteront que manuellement (bouton
                  Run / import).
                </div>
              )}
            </div>
          </SectionAccordion>
        </>
      )}
    </div>
  );
}
