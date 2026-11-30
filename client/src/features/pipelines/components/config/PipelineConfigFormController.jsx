import { useEffect, useRef, useState } from "react";
import { useSession } from "@/features/auth/model/useSession";
import { selectPartnersForTenant } from "@/features/integrations/model/erpConnectionSelectors";
import { useAppSelector } from "@/store/hooks";
import { loadPartnersForTenant } from "@/shared/model/dataLoaders";
import {
  normalizePipelineEnabledChecks,
  normalizePipelineRecordType,
} from "@/constants/integrationWizard";
import { logError } from "@/shared/utils/logError";
import { PipelineConfigCreateView } from "./PipelineConfigCreateView";
import { PipelineConfigWizardView } from "./PipelineConfigWizardView";
import { parseSavedConfig } from "./PipelineConfigFormHelpers";
import { usePipelineConfigSave } from "./usePipelineConfigSave";
import { usePipelineSourceConfig } from "./usePipelineSourceConfig";
import styles from "./PipelineConfigForm.module.css";

export function PipelineConfigForm({
  pipeline,
  tenantId,
  mode: _mode = "wizard",
  importedConfig = null,
  deepEdit = false,
  onCancel,
  onSubmitted,
  onDelete,
  onOpenSeries,
  onRequestImport,
}) {
  const { tenant } = useSession();
  const creationTenantId = pipeline?.tenantId || tenantId || tenant?.id || null;
  const availablePartners = useAppSelector((state) => selectPartnersForTenant(state, creationTenantId));
  // When creating from an imported JSON preset, seed the form from it exactly the way an
  // existing pipeline seeds from its saved config — every field below reads `savedConfig`.
  const savedConfig = pipeline ? parseSavedConfig(pipeline) : (importedConfig ?? {});
  const [wizardStep, setWizardStep] = useState(1);
  const [name, setName] = useState(pipeline?.name ?? importedConfig?.name ?? "");
  const [desc, setDesc] = useState(pipeline?.description ?? savedConfig.description ?? "");
  const freq = savedConfig.schedule?.freq ?? pipeline?.freq ?? "daily";
  const [tolPct, setTolPct] = useState(savedConfig.detection?.tolerancePct ?? savedConfig.tolerancePct ?? pipeline?.tolerancePct ?? 10);
  const [tolDays, setTolDays] = useState(savedConfig.detection?.toleranceDays ?? savedConfig.toleranceDays ?? pipeline?.toleranceDays ?? 10);
  const [kFactor, setKFactor] = useState(savedConfig.detection?.kFactor ?? savedConfig.kFactor ?? pipeline?.kFactor ?? 3);
  const [recordType, setRecordType] = useState(
    normalizePipelineRecordType(
      savedConfig.recordType || pipeline?.recordType,
      pipeline?.kind || pipeline?.templateKey || savedConfig.template,
      "INVOICE",
    ),
  );
  const [enabledChecks, setEnabledChecks] = useState(
    normalizePipelineEnabledChecks(savedConfig.enabledChecks ?? pipeline?.enabledChecks),
  );
  const [provisionalStatuses, setProvisionalStatuses] = useState(
    savedConfig.statusWorkflow?.provisionalStatuses ?? pipeline?.provisionalStatuses ?? '["Reçu","En attente"]',
  );
  const [finalStatuses, setFinalStatuses] = useState(
    savedConfig.statusWorkflow?.finalStatuses ?? pipeline?.finalStatuses ?? '["Comptabilisé","Validé"]',
  );
  const [importStartDate, setImportStartDate] = useState(
    savedConfig.importStartDate ?? savedConfig.statusWorkflow?.importStartDate ?? pipeline?.importStartDate ?? "",
  );
  const [importEndDate, setImportEndDate] = useState(
    savedConfig.importEndDate ?? savedConfig.statusWorkflow?.importEndDate ?? pipeline?.importEndDate ?? "",
  );
  const [scheduleMode, setScheduleMode] = useState(
    savedConfig.schedule?.scheduleMode ?? savedConfig.schedule?.mode ?? pipeline?.scheduleMode ?? "MANUAL",
  );
  const [cronExpression, setCronExpression] = useState(
    savedConfig.schedule?.cronExpression ?? savedConfig.schedule?.cron ?? pipeline?.cronExpression ?? "0 0 2 * * ?",
  );
  const [intervalMinutes, setIntervalMinutes] = useState(
    savedConfig.schedule?.intervalMinutes ?? pipeline?.intervalMinutes ?? "15",
  );
  const contentRef = useRef(null);
  const source = usePipelineSourceConfig({ pipeline, savedConfig, name, setWizardStep });
  const save = usePipelineConfigSave({
    pipeline,
    creationTenantId,
    savedConfig,
    name,
    desc,
    source,
    tolPct,
    tolDays,
    kFactor,
    freq,
    scheduleMode,
    cronExpression,
    intervalMinutes,
    recordType,
    enabledChecks,
    provisionalStatuses,
    finalStatuses,
    importStartDate,
    importEndDate,
    deepEdit,
    onSubmitted,
  });

  useEffect(() => {
    if (creationTenantId) {
      loadPartnersForTenant(creationTenantId).catch((error) => logError("loadPartnersForTenant", error));
    }
  }, [creationTenantId]);

  useEffect(() => {
    contentRef.current?.scrollTo({ top: 0, behavior: "smooth" });
  }, [wizardStep, source.connType]);

  const goNext = async () => {
    setWizardStep((step) => Math.min(step + 1, 2));
  };

  const handleCreate = () => {
    if (!save.canSubmit) return;
    save.persist();
  };

  const toggleEnabledCheck = (check) => {
    setEnabledChecks((current) =>
      current.includes(check) ? current.filter((item) => item !== check) : [...current, check],
    );
  };

  return (
    <div className={styles.shell}>
      {pipeline && !deepEdit ? (
        <PipelineConfigWizardView
          wizardStep={wizardStep}
          setWizardStep={setWizardStep}
          contentRef={contentRef}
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
          tolPct={tolPct}
          setTolPct={setTolPct}
          tolDays={tolDays}
          setTolDays={setTolDays}
          kFactor={kFactor}
          setKFactor={setKFactor}
          onCancel={onCancel}
          onOpenSeries={onOpenSeries}
          formError={save.formError}
          saving={save.saving}
          canSubmit={save.canSubmit}
          handleCreate={handleCreate}
          goNext={goNext}
        />
      ) : (
        <PipelineConfigCreateView
          contentRef={contentRef}
          formError={save.formError}
          creationTenantId={creationTenantId}
          name={name}
          setName={setName}
          recordType={recordType}
          setRecordType={setRecordType}
          desc={desc}
          setDesc={setDesc}
          source={source}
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
          scheduleMode={scheduleMode}
          setScheduleMode={setScheduleMode}
          cronExpression={cronExpression}
          setCronExpression={setCronExpression}
          intervalMinutes={intervalMinutes}
          setIntervalMinutes={setIntervalMinutes}
          onCancel={onCancel}
          onDelete={onDelete && pipeline?.id ? onDelete : null}
          onRequestImport={!pipeline && !importedConfig ? onRequestImport : null}
          saving={save.saving}
          canSubmit={save.canSubmit}
          handleCreate={handleCreate}
        />
      )}
    </div>
  );
}
