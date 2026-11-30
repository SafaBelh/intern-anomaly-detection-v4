import { PIPELINE_DEFS, normalizePipelineRecordType } from "@/constants/integrationWizard";

function pipelineChecks(data) {
  const customPipelines = data.customPipelines || [];
  return [
    { key: "facture", label: PIPELINE_DEFS.facture.label },
    { key: "commande", label: PIPELINE_DEFS.commande.label },
    ...customPipelines.map((pipeline) => ({ key: pipeline.id, label: pipeline.label })),
  ];
}

function requiredRecordType(pipeline, key) {
  const fallback = key === "facture" || key === "commande" ? "INVOICE" : "OTHER";
  return normalizePipelineRecordType(pipeline.recordType, key, fallback);
}

function validateResponsibleParty(errors, { key, label, pipeline, mappings, recordType }) {
  if (!["INVOICE", "COMMANDE"].includes(recordType)) return;
  if (!mappings.supplier || !String(mappings.supplier).trim()) {
    errors.push({ key, label, type: "supplier" });
  }
  if (!pipeline.tenantColumn || !String(pipeline.tenantColumn).trim()) {
    errors.push({ key, label, type: "tenant" });
  }
  if (!pipeline.sourceKeyColumn || !String(pipeline.sourceKeyColumn).trim()) {
    errors.push({ key, label, type: "sourceKey" });
  }
}

function validatePipelineGroupBy({ key, label, pipeline }) {
  if (pipeline.enabled === false) return [];

  const errors = [];
  const groupCols = Array.isArray(pipeline.groupByCols) ? pipeline.groupByCols : [];
  if (pipeline.adapterSql && String(pipeline.adapterSql).trim()) {
    if (groupCols.length === 0) errors.push({ key, label, type: "empty" });
    return errors;
  }

  const mappings = pipeline.fieldMappings || {};
  const recordType = requiredRecordType(pipeline, key);
  if (groupCols.length === 0) {
    errors.push({ key, label, type: "empty" });
    return errors;
  }

  const unmapped = groupCols.filter((col) => !mappings[col] || !String(mappings[col]).trim());
  if (unmapped.length > 0) errors.push({ key, label, type: "unmapped", fields: unmapped });
  validateResponsibleParty(errors, { key, label, pipeline, mappings, recordType });
  return errors;
}

export function getPipelineGroupByErrors(data) {
  const pipelines = data.pipelines || {};
  const errors = [];
  for (const { key, label } of pipelineChecks(data)) {
    errors.push(...validatePipelineGroupBy({ key, label, pipeline: pipelines[key] || {} }));
  }
  return errors;
}

export function getPipelineDateWindowErrors(data) {
  const pipelines = data.pipelines || {};
  return pipelineChecks(data)
    .map(({ key, label }) => ({ key, label, pipeline: pipelines[key] || {} }))
    .filter(({ pipeline }) => pipeline.enabled !== false)
    .filter(({ pipeline }) => pipeline.importStartDate && pipeline.importEndDate && pipeline.importStartDate > pipeline.importEndDate)
    .map(({ key, label }) => ({ key, label }));
}
