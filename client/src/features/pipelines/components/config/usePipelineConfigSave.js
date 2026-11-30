import { useCallback, useMemo, useState } from "react";
import { buildDocumentTemplateFields } from "@/features/integrations/model/adapterWorkbenchModel";
import {
  createPipeline,
  saveStandalonePipelineConfig,
  updatePipelineSettings,
  uploadPipelineCsv,
  uploadPipelineCsvTable,
} from "@/features/pipelines/api/pipelinesApi";
import { updatePipelineStore } from "@/features/pipelines/model/pipelineActions";
import { parseStatusTags } from "./PipelineConfigFormStatusTags";
import {
  apiAuthHeader,
  apiAuthToken,
  safeAlias,
  standaloneKindFor,
  unique,
} from "./PipelineConfigFormHelpers";

const asSet = (arr) => new Set(Array.isArray(arr) ? arr : []);
const sameSet = (a, b) => {
  const sa = asSet(a);
  const sb = asSet(b);
  return sa.size === sb.size && [...sa].every((item) => sb.has(item));
};

// Mirrors the backend diff: which layer must be rebuilt after a deep config edit.
// "docs"   = source/roles changed → documents themselves are stale.
// "series" = only the grouping changed → keep documents, rebuild series + anomalies.
// "none"   = tuning-only edit.
function structuralWipe(oldCfg = {}, newCfg = {}) {
  const g = (cfg, key) => cfg?.[key] ?? "";
  const fm = (cfg) => cfg?.fieldMapping || {};
  const sourceChanged =
    g(oldCfg, "jdbcUrl") !== g(newCfg, "jdbcUrl") ||
    g(oldCfg, "apiEndpoint") !== g(newCfg, "apiEndpoint") ||
    g(oldCfg, "adapterSql") !== g(newCfg, "adapterSql") ||
    g(oldCfg, "sourceKeyColumn") !== g(newCfg, "sourceKeyColumn") ||
    (fm(oldCfg).date ?? "") !== (fm(newCfg).date ?? "") ||
    (fm(oldCfg).amount ?? "") !== (fm(newCfg).amount ?? "");
  if (sourceChanged) return "docs";
  if (!sameSet(oldCfg.groupByCols, newCfg.groupByCols)) return "series";
  return "none";
}

function scheduleConfigFor({ cronExpression, freq, intervalMinutes, scheduleMode }) {
  const parsedIntervalMinutes = Number.parseInt(intervalMinutes, 10) || null;
  return {
    scheduleConfig: {
      freq,
      mode: scheduleMode,
      cron: cronExpression,
      scheduleMode,
      cronExpression,
      intervalMinutes: parsedIntervalMinutes,
    },
    parsedIntervalMinutes,
  };
}

function baseBackendConfigFor({ desc, effectiveImportStatuses, enabledChecks, finalStatuses, importEndDate, importStartDate, kFactor, recordType, scheduleConfig, tolDays, tolPct, provisionalStatuses }) {
  return {
    description: desc || null,
    tolerancePct: tolPct,
    toleranceDays: tolDays,
    kFactor,
    schedule: scheduleConfig,
    importStatusColumn: null,
    importStatuses: effectiveImportStatuses,
    provisionalStatuses: parseStatusTags(provisionalStatuses),
    finalStatuses: parseStatusTags(finalStatuses),
    importStartDate: importStartDate || null,
    importEndDate: importEndDate || null,
    recordType,
    enabledChecks,
  };
}

function wipeConfirmationMessage(wipe) {
  return wipe === "docs"
    ? "⚠ Modifier la source ou les rôles effacera les documents, séries et anomalies de ce pipeline (reconstruits au prochain run). Cliquez de nouveau sur « Sauvegarder » pour confirmer."
    : "⚠ Modifier le regroupement effacera les séries et anomalies de ce pipeline (reconstruites au prochain run). Cliquez de nouveau sur « Sauvegarder » pour confirmer.";
}

async function persistDeepEdit({ baseBackendConfig, buildStandaloneBackendConfig, confirmPending, onSubmitted, pipeline, savedConfig, setConfirmPending, setFormError, setSaving }) {
  const backendConfig = buildStandaloneBackendConfig(baseBackendConfig);
  const wipe = structuralWipe(savedConfig, backendConfig);
  if (wipe !== "none" && !confirmPending) {
    setConfirmPending(true);
    setFormError(wipeConfirmationMessage(wipe));
    return;
  }
  setSaving(true);
  try {
    await saveStandalonePipelineConfig(pipeline.id, backendConfig, { adminTenantId: pipeline.tenantId });
    setConfirmPending(false);
    onSubmitted(pipeline.id);
  } catch (err) {
    setFormError(err.message || "Enregistrement de la configuration impossible");
  } finally {
    setSaving(false);
  }
}

function nextSavedConfig({ desc, importEndDate, importStartDate, kFactor, saved, savedConfig, scheduleConfig, tolDays, tolPct }) {
  return saved?.config ?? {
    ...savedConfig,
    description: desc,
    tolerancePct: Number(tolPct),
    toleranceDays: Number(tolDays),
    kFactor: Number(kFactor),
    schedule: scheduleConfig,
    importStartDate: importStartDate || null,
    importEndDate: importEndDate || null,
  };
}

async function persistExistingPipeline({ desc, importEndDate, importStartDate, kFactor, name, onSubmitted, parsedIntervalMinutes, pipeline, savedConfig, scheduleConfig, scheduleMode, cronExpression, setFormError, setSaving, tolDays, tolPct }) {
  setSaving(true);
  try {
    const saved = await updatePipelineSettings(pipeline.id, {
      name: name.trim(),
      description: desc,
      tolerancePct: Number(tolPct),
      toleranceDays: Number(tolDays),
      kFactor: Number(kFactor),
      schedule: scheduleConfig,
      importStartDate: importStartDate || null,
      importEndDate: importEndDate || null,
      adminTenantId: pipeline.tenantId,
    });
    const nextConfig = nextSavedConfig({ desc, importEndDate, importStartDate, kFactor, saved, savedConfig, scheduleConfig, tolDays, tolPct });
    updatePipelineStore(pipeline.id, {
      ...saved,
      name: name.trim(),
      description: desc,
      tolerancePct: Number(tolPct),
      toleranceDays: Number(tolDays),
      kFactor: Number(kFactor),
      scheduleMode,
      cronExpression,
      intervalMinutes: parsedIntervalMinutes,
      importStartDate: importStartDate || null,
      importEndDate: importEndDate || null,
      config: nextConfig,
      configJson: nextConfig,
    });
    onSubmitted(pipeline.id);
  } catch (err) {
    setFormError(err.message || "Enregistrement du pipeline impossible");
  } finally {
    setSaving(false);
  }
}

async function uploadCreatedCsvSources({ created, creationTenantId, source }) {
  if (source.connType !== "csv" || !created?.id) return;
  if (source.csvSources.length <= 1) {
    const sourceFile = source.csvSources[0]?.file || source.csvFile;
    if (sourceFile) await uploadPipelineCsv(created.id, sourceFile, { adminTenantId: creationTenantId });
    return;
  }
  for (const csvSource of source.csvSources) {
    await uploadPipelineCsvTable(created.id, csvSource.name, csvSource.file, { adminTenantId: creationTenantId });
  }
}

async function persistNewPipeline({ baseBackendConfig, buildStandaloneBackendConfig, creationTenantId, name, onSubmitted, setFormError, setSaving, source, standaloneKind }) {
  setSaving(true);
  try {
    const backendConfig = buildStandaloneBackendConfig(baseBackendConfig);
    const created = await createPipeline({
      adminTenantId: creationTenantId,
      name: name.trim(),
      isCustom: true,
      kind: standaloneKind,
      sourceType: String(source.connType || "JDBC").toUpperCase().replace("REST", "API"),
      config: backendConfig,
    });
    await uploadCreatedCsvSources({ created, creationTenantId, source });
    onSubmitted(created?.id);
  } catch (err) {
    setFormError(err.message || "Enregistrement du pipeline impossible");
  } finally {
    setSaving(false);
  }
}

export function usePipelineConfigSave({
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
  deepEdit = false,
  onSubmitted,
}) {
  const [formError, setFormError] = useState("");
  const [saving, setSaving] = useState(false);
  const [confirmPending, setConfirmPending] = useState(false);
  const canSubmit = name.trim().length >= 2 && (pipeline || creationTenantId) && !saving;
  const standaloneKind = standaloneKindFor(recordType);
  const effectiveImportStatuses = useMemo(
    () => unique([...parseStatusTags(provisionalStatuses), ...parseStatusTags(finalStatuses)]),
    [finalStatuses, provisionalStatuses],
  );
  const dateWindowError = importStartDate && importEndDate && importStartDate > importEndDate
    ? "La date de début d'import doit être antérieure ou égale à la date de fin."
    : "";

  const buildStandaloneBackendConfig = useCallback(
    (baseConfig) => {
      const connectionFields = {
        jdbcUrl: source.connType === "jdbc" ? source.effectiveJdbcUrl : null,
        jdbcUsername: source.connType === "jdbc" ? source.jdbcUser : null,
        jdbcPassword: source.connType === "jdbc" ? source.jdbcPass : null,
        jdbcDriverClassName: source.connType === "jdbc" ? source.driverClassName : null,
        apiEndpoint: source.connType === "api" ? source.apiUrl : null,
        authHeader: source.connType === "api" && source.apiToken.trim() ? apiAuthHeader(source.apiAuth) : null,
        authToken: source.connType === "api" ? apiAuthToken(source.apiAuth, source.apiToken) : null,
        csvFilePath: savedConfig.csvFilePath || null,
      };
      const tpl = buildDocumentTemplateFields(source.adapterState);
      return {
        ...baseConfig,
        kind: standaloneKind,
        isCustom: true,
        ...connectionFields,
        adapterSql: tpl.adapterSql || "",
        sourceKeyColumn: tpl.sourceKeyColumn || null,
        importStatusColumn: tpl.importStatusColumn || null,
        provisionalStatuses: tpl.provisionalStatuses || [],
        finalStatuses: tpl.finalStatuses || [],
        importStatuses: tpl.importStatuses || [],
        fieldMapping: tpl.fieldMappings || { amount: "", date: "", status: "" },
        extraFields: tpl.extraFields || [],
        groupByCols: tpl.groupByCols || [],
        groupCols: tpl.groupByCols || [],
        budgetAxisCols: tpl.budgetAxisCols || [],
        budgetAxisColumns: tpl.budgetAxisColumns || {},
        tables: source.connType === "csv" ? source.csvSources.map((s) => ({ name: s.name, alias: safeAlias(s.name) })) : [],
        joins: [],
        conditions: [],
      };
    },
    [savedConfig.csvFilePath, source, standaloneKind],
  );

  const validateStandalone = useCallback(() => {
    if (!creationTenantId) return "Sélectionnez un tenant avant de créer un pipeline.";
    if (source.connType === "jdbc" && (!source.effectiveJdbcUrl || !source.jdbcUser)) {
      return "Renseignez l'URL JDBC complète et l'utilisateur SQL.";
    }
    if (source.connType === "csv" && Object.keys(source.csvTableRows).length === 0) {
      return "Ajoutez un ou plusieurs fichiers CSV avant de coller la requête.";
    }
    if (source.connType === "api" && !source.apiUrl.trim()) return "Renseignez l'URL de l'API.";
    if (!source.adapterState.adapterSql?.trim()) return "Collez la requête SQL de l'adaptateur.";
    const roles = source.adapterState.roles || {};
    if (!roles.date) return "Cliquez le rôle Date sur une colonne du résultat.";
    if (!roles.amount) return "Cliquez le rôle Montant sur une colonne du résultat.";
    if (!roles.key) return "Cliquez le rôle Clé source sur une colonne du résultat.";
    return "";
  }, [creationTenantId, source]);

  const persist = useCallback(async () => {
    if (!canSubmit) return;
    setFormError("");
    const needsSourceValidation = !pipeline || deepEdit;
    const validationError = dateWindowError || (needsSourceValidation ? validateStandalone() : "");
    if (validationError) {
      setFormError(validationError);
      return;
    }
    const { scheduleConfig, parsedIntervalMinutes } = scheduleConfigFor({ cronExpression, freq, intervalMinutes, scheduleMode });
    const baseBackendConfig = baseBackendConfigFor({ desc, effectiveImportStatuses, enabledChecks, finalStatuses, importEndDate, importStartDate, kFactor, recordType, scheduleConfig, tolDays, tolPct, provisionalStatuses });

    if (pipeline && deepEdit) {
      await persistDeepEdit({ baseBackendConfig, buildStandaloneBackendConfig, confirmPending, onSubmitted, pipeline, savedConfig, setConfirmPending, setFormError, setSaving });
      return;
    }

    if (pipeline) {
      await persistExistingPipeline({ desc, importEndDate, importStartDate, kFactor, name, onSubmitted, parsedIntervalMinutes, pipeline, savedConfig, scheduleConfig, scheduleMode, cronExpression, setFormError, setSaving, tolDays, tolPct });
      return;
    }
    await persistNewPipeline({ baseBackendConfig, buildStandaloneBackendConfig, creationTenantId, name, onSubmitted, setFormError, setSaving, source, standaloneKind });
  }, [
    buildStandaloneBackendConfig,
    canSubmit,
    confirmPending,
    creationTenantId,
    cronExpression,
    deepEdit,
    desc,
    dateWindowError,
    effectiveImportStatuses,
    enabledChecks,
    finalStatuses,
    freq,
    importEndDate,
    importStartDate,
    intervalMinutes,
    kFactor,
    name,
    onSubmitted,
    pipeline,
    provisionalStatuses,
    recordType,
    savedConfig,
    scheduleMode,
    source,
    standaloneKind,
    tolDays,
    tolPct,
    validateStandalone,
  ]);

  return { formError, saving, canSubmit, persist };
}
