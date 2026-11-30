
// Connector wizard shell: the step navigation, validation gating, and save/deploy flow
// that mounts each wizard step (Identity, Connection, Pipelines, Budget,
// Tenants, DataPreview, Summary) and the ERP report. Extracted from IntegrationsView.

import { useState, useMemo, useEffect, useRef } from "react";
import { createPortal } from "react-dom";
import { ArrowLeft, ArrowRight, Check, FileBarChart, Maximize2, Minimize2, Plug, RefreshCw, Wand2, X } from "lucide-react";
import { WIZARD_STEPS, buildApiSchema, buildCsvSchema, inferSchemaRelations } from "@/constants/integrationWizard";
import { useToast } from "@/contexts/toastContextValue";
import { INTEGRATION_COLORS } from "@/features/integrations/utils/theme";
import { toConnectorApiPayload } from "@/features/integrations/api/connectorApi";
import { describeConnectorTables, listConnectorTables, previewConnectorConnection } from "@/features/integrations/api/IntegrationAdminApi";
import { BudgetStep } from "@/features/integrations/components/budget/BudgetStep";
import { PipelinesStep } from "@/features/integrations/components/pipelines/PipelinesStep";
import { getPipelineDateWindowErrors, getPipelineGroupByErrors } from "@/features/integrations/model/PipelineValidation";
import { TenantsStep } from "@/features/integrations/components/tenants/TenantsStep";
import { IdentityStep, ConnectionStep, DataPreviewStep, SummaryStep } from "@/features/integrations/components/wizard/WizardSteps";
import { ConnectorWizardSidebar } from "./ConnectorWizardSidebar";
import { ERPReportModal } from "@/features/integrations/components/report/ERPReportModal";
import styles from "./ConnectorWizardModal.module.css";

const progressClassByStep = [
  styles.progress13,
  styles.progress25,
  styles.progress38,
  styles.progress50,
  styles.progress63,
  styles.progress75,
  styles.progress100,
];

function pipelineGroupByMessage(errors) {
  const unmapped = errors.find(e => e.type === "unmapped");
  const supplier = errors.find(e => e.type === "supplier");
  const tenant = errors.find(e => e.type === "tenant");
  const sourceKey = errors.find(e => e.type === "sourceKey");
  if (unmapped) return `Le champ de regroupement « ${unmapped.fields[0]} » (${unmapped.label}) doit être mappé à une colonne source.`;
  if (supplier) return `Le fournisseur est requis pour ${supplier.label}. Mappez la colonne « Fournisseur (responsable) ».`;
  if (tenant) return `La colonne tenant est requise pour ${tenant.label} (filtre d'import par external id).`;
  if (sourceKey) return `La clé source (incrémental) est requise pour ${sourceKey.label}.`;
  return `Sélectionnez au moins un champ de regroupement pour: ${errors.map(e => e.label).join(", ")}.`;
}

function makeIdentitySnap(d) {
  return JSON.stringify({ name: d.name, color: d.color, description: d.description, logo: d.logo, authType: d.authType });
}

function makePipelineSnap(d) {
  return JSON.stringify({ pipelines: d.pipelines, customPipelines: d.customPipelines, selectedTables: d.selectedTables });
}

function applySavedConnector(setData, saved) {
  if (saved?.id) setData(prev => ({ ...prev, ...saved, id: saved.id, tenants: prev.tenants }));
}

function connectorIdFor(data, initialData) {
  if (data.jdbcUrl?.includes("sap")) return "c1";
  if (data.jdbcUrl?.includes("sage") || data.jdbcUrl?.includes("sqlserver") || initialData?.id === "c2") return "c2";
  if (initialData?.id === "c1") return "c1";
  return null;
}

// On small JDBC sources we still auto-select every table (convenience). Above this many tables
// we leave the selection empty so the admin picks explicitly — describing hundreds of tables'
// columns just to prefill a checkbox list is exactly the cost the lazy split avoids.
const AUTO_SELECT_TABLE_CAP = 25;

function rawSchemaForWizard(data, discoveredSchema) {
  if (data.connectionType === "csv") return buildCsvSchema(data.csvFiles || []);
  if (data.connectionType === "api") return buildApiSchema(data.apiResources || []);
  return discoveredSchema;
}

function selectedSchema(rawSchema, selectedTables) {
  if (!rawSchema) return null;
  const sel = selectedTables || [];
  if (sel.length === 0) return { ...rawSchema, rels: inferSchemaRelations(rawSchema.tables || [], rawSchema.rels || []) };
  const tables = rawSchema.tables.filter(t => sel.includes(t.name));
  const tableNames = new Set(tables.map(t => t.name));
  const rels = inferSchemaRelations(tables, rawSchema.rels || []).filter(r => tableNames.has(r.from) && tableNames.has(r.to));
  return { tables, rels };
}

// The Connexion-step table selector needs table NAMES only. For JDBC those come from the cheap
// phase-1 list (tableList); CSV/API build their schema — with columns — client-side.
function schemaForConnectionData(data, tableList, discoveredSchema) {
  if (data.connectionType === "csv") return buildCsvSchema(data.csvFiles || []);
  if (data.connectionType === "api") return buildApiSchema(data.apiResources || []);
  if (tableList) return { tables: tableList, rels: [] };
  return discoveredSchema;
}

// A JDBC source ready to be listed/described (needs URL + password).
function jdbcReady(data) {
  return data.connectionType === "jdbc" && data.jdbcUrl?.trim() && data.jdbcPassword?.trim();
}

// Stable key for a table selection so we describe each distinct selection only once.
function selectionKey(selectedTables) {
  return (selectedTables || []).slice().sort().join("|");
}

function FamilyModelConnectionNotice() {
  return (
    <div style={{ padding: "16px 18px", borderRadius: 12, border: "1px dashed rgba(59,91,219,.35)", background: "rgba(59,91,219,.05)", color: "#334155", fontSize: 12.5, lineHeight: 1.6 }}>
      <div style={{ fontWeight: 700, marginBottom: 6 }}>Modèle partagé — pas de connexion ici</div>
      Ce modèle ne stocke <b>aucune base de données</b>. Chaque base (ci-dessous dans « Intégrations »)
      connecte sa propre base et hérite de cette configuration. Définissez ici uniquement la
      configuration partagée : <b>pipelines, requêtes adaptateur, regroupement des séries et budget</b>.
      À l'enregistrement, elle est synchronisée sur toutes les bases de la famille.
    </div>
  );
}

function renderWizardStep({ connId, data, discoverSchema, familyModel, initialData, onDelete, persistAndKeepOpen, saveConnector, schema, schemaForConnection, setData, testConnection, step }) {
  switch (step) {
    case 1: return <IdentityStep data={data} setData={setData} />;
    case 2: return familyModel
      ? <FamilyModelConnectionNotice />
      : <ConnectionStep data={data} setData={setData} schema={schemaForConnection} onTestConnection={testConnection} onDiscoverSchema={discoverSchema} />;
    case 3: return <PipelinesStep data={data} setData={setData} schema={schema} />;
    case 4: return <BudgetStep data={data} setData={setData} schema={schema} connId={connId || "generic"} />;
    case 5: return <TenantsStep data={data} setData={setData} onPersist={persistAndKeepOpen} />;
    case 6: return <DataPreviewStep data={data} setData={setData} schema={schema} />;
    case 7: return <SummaryStep data={data} onSave={saveConnector} onDelete={onDelete} initialData={initialData} />;
    default: return null;
  }
}

function WizardHeaderActions({
  hasUnsavedIdentity,
  hasUnsavedPipeline,
  isEditing,
  isFullscreen,
  onClose,
  onSaveIdentity,
  openReport,
  setIsFullscreen,
  syncingTemplates,
  syncTemplates,
}) {
  return (
    <div className={styles.headerActions}>
      {hasUnsavedIdentity && (
        <button onClick={onSaveIdentity} className={`${styles.actionButton} ${styles.saveAction}`}>
          <Check size={13} /> Sauvegarder
        </button>
      )}
      {hasUnsavedPipeline && (
        <button
          onClick={syncTemplates}
          disabled={syncingTemplates}
          className={`${styles.actionButton} ${styles.syncAction}`}
          title="Sauvegarde les templates puis applique la config/planification aux pipelines déjà déployés"
        >
          <RefreshCw size={13} className={syncingTemplates ? "spin" : ""} /> Appliquer aux tenants
        </button>
      )}
      {isEditing && (
        <button onClick={openReport} className={`${styles.actionButton} ${styles.reportAction}`}>
          <FileBarChart size={13} /> Rapport
        </button>
      )}
      <button onClick={() => setIsFullscreen(p => !p)} className={styles.iconButton}>
        {isFullscreen ? <Minimize2 size={13} /> : <Maximize2 size={13} />}
      </button>
      <button onClick={onClose} className={styles.iconButton}>
        <X size={14} />
      </button>
    </div>
  );
}

function WizardHeader({ isEditing, ...actionProps }) {
  return (
    <div className={styles.header}>
      <div className={styles.headerLeft}>
        <div className={styles.headerIcon}>
          <Plug size={15} color="#fff" />
        </div>
        <div className={styles.headerDivider} />
        <div>
          <div className={styles.headerTitle}>{isEditing ? "Modifier le connecteur" : "Nouveau connecteur ERP"}</div>
          <div className={styles.headerSubtitle}>Moteur anomalie · Prévision budgétaire</div>
        </div>
      </div>
      <WizardHeaderActions isEditing={isEditing} {...actionProps} />
    </div>
  );
}

function WizardPrefillBanner({ fromJsonImport }) {
  if (!fromJsonImport) return null;
  return (
    <div className={styles.prefillBanner}>
      <Wand2 size={14} color="#1d4ed8" />
      <span className={styles.prefillStrong}>Prérempli depuis le JSON de l'assistant.</span>
      <span className={styles.prefillText}>Vérifiez chaque étape avant d'enregistrer — rien n'est sauvegardé ni déployé automatiquement.</span>
    </div>
  );
}

function WizardFooter({ goToStep, isLastStep, saveInPlace, savingInPlace, setStep, step }) {
  return (
    <div className={styles.footer}>
      <button onClick={() => setStep(s => s - 1)} disabled={step === 1} className={`btn btn-ghost ${styles.prevButton}`}>
        <ArrowLeft size={13} /> Précédent
      </button>
      <div className={styles.footerDots}>
        {WIZARD_STEPS.map((wizardStep, i) => (
          <button key={wizardStep.id} type="button" aria-label={`Étape ${i + 1}`} onClick={() => goToStep(i + 1)}
            className={`${styles.footerDot} ${step > i + 1 ? styles.footerDotDone : ""} ${step === i + 1 ? styles.footerDotActive : ""}`} />
        ))}
      </div>
      <div className={styles.footerActions}>
        {!isLastStep && (
          <button onClick={saveInPlace} disabled={savingInPlace} className="btn btn-ghost" title="Enregistrer les modifications depuis n'importe quelle étape">
            {savingInPlace ? <RefreshCw size={13} className="spin" /> : <Check size={13} />} Enregistrer
          </button>
        )}
        {step < WIZARD_STEPS.length ? (
          <button onClick={() => goToStep(step + 1)} className="btn btn-primary">Suivant <ArrowRight size={13} /></button>
        ) : (
          <button disabled className={`btn btn-ghost ${styles.nextDisabled}`}>Suivant <ArrowRight size={13} /></button>
        )}
      </div>
    </div>
  );
}

function WizardBody({ cur, footerProps, goToStep, progress, progressFillClass, step, stepContent }) {
  return (
    <div className={styles.body}>
      <ConnectorWizardSidebar
        step={step}
        progress={progress}
        progressFillClass={progressFillClass}
        goToStep={goToStep}
      />

      <div className={styles.main}>
        <div className={styles.mainHeader}>
          <div className={styles.mainTitleRow}>
            <div className={styles.mainIconBox}>
              <cur.Icon size={18} color={INTEGRATION_COLORS.red} />
            </div>
            <div>
              <div className={`serif ${styles.mainTitle}`}>{cur.label}</div>
              <div className={styles.mainSubtitle}>
                {cur.desc}
                <span className={styles.stepBadge}>{step}/{WIZARD_STEPS.length}</span>
              </div>
            </div>
          </div>
        </div>

        <div key={step} className={`scroll fade-in ${styles.content}`}>
          {stepContent}
        </div>

        <WizardFooter {...footerProps} />
      </div>
    </div>
  );
}

function WizardModalContent({ bodyProps, fromJsonImport, headerProps }) {
  return (
    <>
      <WizardHeader {...headerProps} />
      <WizardPrefillBanner fromJsonImport={fromJsonImport} />
      <WizardBody {...bodyProps} />
    </>
  );
}

function WizardModalShell({ isFullscreen, modalContent, onBackdropClose }) {
  if (isFullscreen) return <div className={styles.fullscreenWrapper}>{modalContent}</div>;
  return createPortal(
    <div className={styles.overlay}>
      <button type="button" className={styles.overlayBackdrop} aria-label="Fermer" onClick={onBackdropClose} />
      <dialog open className={styles.modal}>
        {modalContent}
      </dialog>
    </div>,
    document.body
  );
}

export function ConnectorWizardModal({ open, initialData = {}, onClose, onSave, onDelete, onSyncTemplates, onPersist }) {
  const toast = useToast();
  const [step, setStep] = useState(1);
  const [isFullscreen, setIsFullscreen] = useState(false);
  const [savedSnapshot, setSavedSnapshot] = useState(null);
  const [savedPipelineSnapshot, setSavedPipelineSnapshot] = useState(null);
  const [showReport, setShowReport] = useState(false);
  const [discoveredSchema, setDiscoveredSchema] = useState(initialData?.__importedSchema || null);
  // JDBC lazy discovery: tableList = cheap phase-1 names (drives the selector); discoveredSchema
  // holds the phase-2 described columns/relations for the currently-selected tables.
  const [tableList, setTableList] = useState(initialData?.__importedSchema?.tables || null);
  const fromJsonImport = initialData?.__importSource === "assistant-json-import";
  // Family "Configurer le modèle": edit the shared config only — the Connexion/DB step is
  // replaced by a notice, since the model holds no connection (each base has its own).
  const familyModel = initialData?.__familyModel === true;

  const [data, setData] = useState({
    name: "", connectorType: "ERP", authType: "NONE", description: "", color: "#D94F3D", logo: "",
    jdbcUrl: "", jdbcUsername: "", jdbcPassword: "", jdbcDriverClassName: "org.postgresql.Driver",
    apiEndpoint: "", apiAuthToken: "", apiResources: [], csvFiles: [], connectionType: "jdbc",
    selectedTables: [], pipelines: {}, tableRoles: {}, customPipelines: [],
    budgetSourceTables: [], budgetAmountCols: [],
    budgetFormula: [], budgetPreset: null, budgetAgg: "SUM",
    budgetTemplate: null,
    widgetConfig: null,
    tenants: [], generatedData: {},
    ...initialData,
  });

  const isEditing = !!initialData?.id;

  const [initialIdentitySnap] = useState(() => makeIdentitySnap(initialData));
  const [initialPipeSnap] = useState(() => makePipelineSnap(initialData));

  const hasUnsavedIdentity = isEditing && makeIdentitySnap(data) !== (savedSnapshot || initialIdentitySnap);
  const hasUnsavedPipeline = isEditing && makePipelineSnap(data) !== (savedPipelineSnapshot || initialPipeSnap);

  const openReport = () => {
    if (hasUnsavedIdentity || hasUnsavedPipeline) {
      toast("Sauvegardez ou synchronisez les changements avant d'ouvrir le rapport.", "warning");
      return;
    }
    setShowReport(true);
  };

  const ensurePipelineGroupBy = () => {
    const errors = getPipelineGroupByErrors(data);
    if (errors.length === 0) return true;
    toast(pipelineGroupByMessage(errors), "error");
    setStep(4);
    return false;
  };

  const ensurePipelineDateWindow = () => {
    const errors = getPipelineDateWindowErrors(data);
    if (errors.length === 0) return true;
    toast(`Fenêtre d'import invalide pour: ${errors.map(e => e.label).join(", ")}.`, "error");
    setStep(4);
    return false;
  };

  // Free navigation between steps — missing group-by/supplier must NOT block
  // moving through the wizard, only saving/deploying (see saveConnector).
  const goToStep = (nextStep) => {
    setStep(nextStep);
  };

  const saveConnector = () => {
    if (!ensurePipelineDateWindow()) return;
    if (!ensurePipelineGroupBy()) return;
    onSave(data);
  };

  // Save in place (wizard stays open) and propagate the new connector id so
  // the Tenants step can deploy right after the first save.
  const persistAndKeepOpen = async () => {
    if (!ensurePipelineDateWindow()) return null;
    if (!ensurePipelineGroupBy()) return null;
    const saved = await onPersist?.(data);
    // Keep the in-wizard tenant list: the saved/normalized connector comes back
    // with empty `tenants` (they're deploy-time entities), so `...saved` would
    // wipe the external ids the user just configured.
    applySavedConnector(setData, saved);
    return saved;
  };

  // B2: save (create or update) from ANY wizard step — no need to walk to the
  // last step. Does NOT force the groupBy gate (that blocks at deploy time), so a
  // draft can be persisted early; refreshes the change snapshots so the header
  // "unsaved" buttons clear.
  const [savingInPlace, setSavingInPlace] = useState(false);
  const [syncingTemplates, setSyncingTemplates] = useState(false);
  const saveInPlace = async () => {
    if (savingInPlace) return;
    if (!ensurePipelineDateWindow()) return;
    setSavingInPlace(true);
    try {
      const saved = await onPersist?.(data);
      applySavedConnector(setData, saved);
      setSavedSnapshot(makeIdentitySnap(data));
      setSavedPipelineSnapshot(makePipelineSnap(data));
      toast("Connecteur enregistré", "success");
    } catch (e) {
      toast(e.message || "Sauvegarde impossible", "error");
    } finally {
      setSavingInPlace(false);
    }
  };

  const syncTemplates = async () => {
    if (syncingTemplates) return;
    if (!ensurePipelineDateWindow()) return;
    if (!ensurePipelineGroupBy()) return;
    setSyncingTemplates(true);
    try {
      await onSyncTemplates?.(data);
      setSavedPipelineSnapshot(makePipelineSnap(data));
    } catch (e) {
      toast(e.message || "Synchronisation impossible", "error");
    } finally {
      setSyncingTemplates(false);
    }
  };

  const testConnection = async () => {
    const payload = toConnectorApiPayload(data);
    return previewConnectorConnection(data.id, payload);
  };

  // Phase 1 — cheap: list table NAMES only (fast even on a 900-table source). Populates the
  // selector; on a small schema we still auto-select every table for convenience. Wired to the
  // Connexion step's « Tester la connexion » button (and the effect below as a fallback).
  const discoverSchema = async () => {
    const payload = toConnectorApiPayload(data);
    const res = await listConnectorTables(data.id, payload);
    if (res?.status === "ok") {
      const tables = res.tables || [];
      setTableList(tables);
      setData(prev => {
        let selectedTables = prev.selectedTables;
        if (!selectedTables?.length) {
          selectedTables = [];
          if (tables.length <= AUTO_SELECT_TABLE_CAP) selectedTables = tables.map(t => t.name);
        }
        return { ...prev, selectedTables };
      });
      return { tables, rels: [] };
    }
    throw new Error(res?.message || "Impossible de lister les tables");
  };

  // Phase 2 — scoped: describe ONLY the selected tables (columns + relations). Persists the
  // discovered FK relations on the connector so the backend can self-heal a pipeline's JOIN graph.
  const describeSelectedTables = async (selected) => {
    const names = selected || data.selectedTables || [];
    if (!names.length) return null;
    const payload = toConnectorApiPayload(data);
    const res = await describeConnectorTables(data.id, payload, names);
    if (res?.status === "ok") {
      const tables = res.tables || [];
      const schema = { tables, rels: inferSchemaRelations(tables, res.rels || []) };
      setDiscoveredSchema(schema);
      setData(prev => ({ ...prev, schemaRels: schema.rels || [] }));
      return schema;
    }
    throw new Error(res?.message || "Impossible de décrire les tables");
  };

  // Best-effort auto-discovery for JDBC: ensure the table list exists, then describe the picked
  // tables when the user reaches Pipelines/Budget. CSV/API build their schema client-side, so they
  // need neither call. A bad connection just leaves the pickers empty — « Tester la connexion »
  // on the Connexion step surfaces the exact error.
  const discoveringRef = useRef(false);
  const describedKeyRef = useRef(null);
  useEffect(() => {
    if (!jdbcReady(data) || discoveringRef.current) return;
    const needsPickers = step === 3 || step === 4;
    if (!needsPickers && !(step === 2 && !tableList)) return;

    discoveringRef.current = true;
    Promise.resolve()
      .then(async () => {
        if (!tableList) await discoverSchema();
        if (!needsPickers) return;
        const key = selectionKey(data.selectedTables);
        if (!data.selectedTables?.length || (describedKeyRef.current === key && discoveredSchema)) return;
        await describeSelectedTables(data.selectedTables);
        describedKeyRef.current = key;
      })
      .catch(() => { /* surfaced via « Tester la connexion »; pickers stay empty */ })
      .finally(() => { discoveringRef.current = false; });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [step, tableList, data.selectedTables, data.connectionType, data.jdbcUrl, data.jdbcPassword, discoveredSchema]);

  const connId = connectorIdFor(data, initialData);
  const rawSchema = rawSchemaForWizard(data, discoveredSchema);
  const schema = useMemo(() => selectedSchema(rawSchema, data.selectedTables), [rawSchema, data.selectedTables]);
  const schemaForConnection = useMemo(() => schemaForConnectionData(data, tableList, discoveredSchema), [data, tableList, discoveredSchema]);

  if (!open) return null;

  const progress = Math.round((step / WIZARD_STEPS.length) * 100);
  const cur = WIZARD_STEPS[step - 1];
  const isLastStep = step >= WIZARD_STEPS.length;
  const progressFillClass = `${styles.progressFill} ${progressClassByStep[step - 1] || styles.progress100}`;

  const saveIdentityChanges = () => {
    if (!ensurePipelineDateWindow()) return;
    if (!ensurePipelineGroupBy()) return;
    onSave(data);
    setSavedSnapshot(makeIdentitySnap(data));
  };
  const stepContent = renderWizardStep({
    connId,
    data,
    discoverSchema,
    familyModel,
    initialData,
    onDelete,
    persistAndKeepOpen,
    saveConnector,
    schema,
    schemaForConnection,
    setData,
    step,
    testConnection,
  });
  const footerProps = { goToStep, isLastStep, saveInPlace, savingInPlace, setStep, step };
  const modalContent = (
    <WizardModalContent
      fromJsonImport={fromJsonImport}
      headerProps={{
        hasUnsavedIdentity,
        hasUnsavedPipeline,
        isEditing,
        isFullscreen,
        onClose: () => onClose(data),
        onSaveIdentity: saveIdentityChanges,
        openReport,
        setIsFullscreen,
        syncingTemplates,
        syncTemplates,
      }}
      bodyProps={{ cur, footerProps, goToStep, progress, progressFillClass, step, stepContent }}
    />
  );
  const wrapper = <WizardModalShell isFullscreen={isFullscreen} modalContent={modalContent} onBackdropClose={onClose} />;

  return (
    <>
      {!showReport && (isFullscreen ? createPortal(wrapper, document.body) : wrapper)}
      {showReport && (
        <ERPReportModal
          integration={{ ...data, ...initialData }}
          onClose={() => setShowReport(false)}
        />
      )}
    </>
  );
}
