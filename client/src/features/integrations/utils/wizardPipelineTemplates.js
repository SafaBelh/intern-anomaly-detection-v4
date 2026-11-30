import {
  PIPELINE_DEFS,
  normalizePipelineEnabledChecks,
  normalizePipelineRecordType,
} from "@/constants/integrationWizard";

function effectivePipelineGroupBy(key, pipeline = {}) {
  const explicit = Array.isArray(pipeline.groupByCols) ? pipeline.groupByCols.filter(Boolean) : [];
  if (key === "commande") {
    const valid = explicit.filter((col) => !/supplier|fournisseur/i.test(String(col)));
    return valid.length > 0 ? valid : PIPELINE_DEFS.commande.defaultGroupByCols;
  }
  if (explicit.length > 0) return explicit;
  return key === "facture" ? PIPELINE_DEFS.facture.defaultGroupByCols : [];
}

// Standard mapping keys handled by FieldMappingDTO server-side; anything else
// must travel as an extraField {column, alias} to be selected and grouped on.
const STANDARD_FIELD_KEYS = new Set([
  "supplier",
  "supplierName",
  "amount",
  "date",
  "invoiceDate",
  "label",
  "status",
  "commandeRef",
  "commandeDate",
  "budgetCode",
  "category",
]);

function templateRecordType(key, pipeline) {
  const fallback = key === "facture" || key === "commande" ? "INVOICE" : "OTHER";
  return normalizePipelineRecordType(pipeline.recordType, key, fallback);
}

function derivedExtraFields(fm, userFields, extraAliases) {
  return userFields
    .filter(
      (f) => f.key && fm[f.key] && !STANDARD_FIELD_KEYS.has(f.key) && !extraAliases.has(f.key),
    )
    .map((f) => ({ column: fm[f.key], alias: f.key }));
}

function supplierExtraFields(fm, extraAliases, recordType) {
  const hasSupplier = fm.supplier && String(fm.supplier).trim() && !extraAliases.has("supplier");
  return ["INVOICE", "COMMANDE"].includes(recordType) && hasSupplier
    ? [{ column: fm.supplier, alias: "supplier" }]
    : [];
}

function budgetAxisConfig(axes, pipeline, recordType, effectiveGroupBy) {
  if (axes.length) {
    const budgetAxisColumns = {};
    for (const axis of axes) {
      const col = axis.sourceColumns?.[recordType];
      if (col && String(col).trim()) budgetAxisColumns[axis.key] = col;
    }
    return { budgetAxisCols: axes.map((axis) => axis.key), budgetAxisColumns };
  }

  let budgetAxisCols = effectiveGroupBy;
  if (Array.isArray(pipeline.budgetAxisCols) && pipeline.budgetAxisCols.filter(Boolean).length) {
    budgetAxisCols = pipeline.budgetAxisCols;
  } else if (Array.isArray(pipeline.budgetAxis) && pipeline.budgetAxis.filter(Boolean).length) {
    budgetAxisCols = pipeline.budgetAxis;
  }
  return { budgetAxisCols: budgetAxisCols.filter(Boolean), budgetAxisColumns: {} };
}

function preparePipelineTemplateEntry(key, pipeline, axes) {
  const fm = pipeline?.fieldMappings || {};
  const userFields = pipeline?.userFields || [];
  const existingExtras = pipeline?.extraFields || [];
  const extraAliases = new Set(existingExtras.map((e) => e.alias));
  const recordType = templateRecordType(key, pipeline);
  const effectiveGroupBy = effectivePipelineGroupBy(key, pipeline);
  const { budgetAxisCols, budgetAxisColumns } = budgetAxisConfig(axes, pipeline, recordType, effectiveGroupBy);

  return [
    key,
    {
      ...pipeline,
      recordType,
      enabledChecks: normalizePipelineEnabledChecks(pipeline.enabledChecks),
      extraFields: [...existingExtras, ...derivedExtraFields(fm, userFields, extraAliases), ...supplierExtraFields(fm, extraAliases, recordType)],
      groupByCols: effectiveGroupBy,
      importStartDate: pipeline.importStartDate || null,
      importEndDate: pipeline.importEndDate || null,
      provisionalStatuses: Array.isArray(pipeline.provisionalStatuses) ? pipeline.provisionalStatuses.filter(Boolean) : [],
      finalStatuses: Array.isArray(pipeline.finalStatuses) ? pipeline.finalStatuses.filter(Boolean) : [],
      budgetAxisCols,
      budgetAxisColumns,
      tolerancePct: Number(pipeline.tolerancePct ?? 10),
      toleranceDays: Number(pipeline.toleranceDays ?? 10),
    },
  ];
}

export function preparePipelineTemplates(pipelines = {}, budgetAxes = []) {
  const axes = Array.isArray(budgetAxes) ? budgetAxes.filter((a) => a?.key) : [];
  return Object.fromEntries(
    Object.entries(pipelines).map(([key, pipeline]) => preparePipelineTemplateEntry(key, pipeline, axes)),
  );
}
