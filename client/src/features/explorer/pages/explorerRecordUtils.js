export const RECORD_TYPE_OPTIONS = [
  { value: "INVOICE", label: "Factures", singular: "facture", plural: "factures", dataset: "factures", source: "DOCUMENTS" },
  { value: "COMMANDE", label: "Commandes", singular: "commande", plural: "commandes", dataset: "commandes", source: "DOCUMENTS" },
  { value: "OTHER", label: "Autres", singular: "document", plural: "documents", dataset: "documents", source: "DOCUMENTS" },
];

const SUPPLIER_ALIAS = "supplier";
export const COMMANDE_LINK_ALIAS = "commande_link";

export function optionForRecordType(recordType) {
  return RECORD_TYPE_OPTIONS.find((option) => option.value === recordType) || RECORD_TYPE_OPTIONS[0];
}

export function readPipelineConfig(pipeline) {
  const raw = pipeline?.config ?? pipeline?.configJson ?? {};
  if (typeof raw === "string") {
    try { return JSON.parse(raw); } catch { return {}; }
  }
  return raw && typeof raw === "object" ? raw : {};
}

export function pipelineRecordType(pipeline) {
  const config = readPipelineConfig(pipeline);
  const raw = String(pipeline?.recordType || config.recordType || pipeline?.kind || config.kind || pipeline?.templateKey || config.templateKey || "INVOICE").toUpperCase();
  if (raw === "FACTURE" || raw === "INVOICE") return "INVOICE";
  if (raw === "COMMANDE") return "COMMANDE";
  return "OTHER";
}

export function groupFieldLabel(field) {
  if (!field) return "";
  const text = String(field);
  return (text.includes(".") ? text.slice(text.lastIndexOf(".") + 1) : text).trim();
}

function friendlyFieldLabel(field, config = {}) {
  const raw = groupFieldLabel(field);
  const labels = config.dimLabels && typeof config.dimLabels === "object" ? config.dimLabels : {};
  const direct = labels[field] || labels[raw];
  if (direct && String(direct).trim()) return String(direct).trim();
  const canonical = canonicalFieldKey(field);
  const labeledKey = Object.keys(labels).find((key) => canonicalFieldKey(key) === canonical);
  if (labeledKey && String(labels[labeledKey]).trim()) return String(labels[labeledKey]).trim();
  const extra = Array.isArray(config.extraFields)
    ? config.extraFields.find((item) => item && canonicalFieldKey(item.column) === canonical && item.alias)
    : null;
  return extra?.alias || raw;
}

export function canonicalFieldKey(field) {
  return groupFieldLabel(field).toLowerCase() || String(field || "").trim().toLowerCase();
}

export function groupColsForPipeline(config) {
  if (Array.isArray(config.groupByCols) && config.groupByCols.length > 0) return config.groupByCols;
  if (Array.isArray(config.groupCols) && config.groupCols.length > 0) return config.groupCols;
  return [];
}

export function budgetAxisDefsForPipeline(config) {
  const axisKeys = Array.isArray(config.budgetAxisCols) ? config.budgetAxisCols.filter(Boolean) : [];
  const mappedColumns = config.budgetAxisColumns && typeof config.budgetAxisColumns === "object" ? config.budgetAxisColumns : {};
  const extras = Array.isArray(config.extraFields) ? config.extraFields : [];
  const columnForAxis = (key) => {
    const mapped = mappedColumns[key];
    if (mapped && String(mapped).trim()) return String(mapped).trim();
    const extra = extras.find((item) => item && String(item.alias || "").trim().toLowerCase() === key.toLowerCase());
    if (extra?.column && String(extra.column).trim()) return String(extra.column).trim();
    return key;
  };
  const seen = new Set();
  return axisKeys.map((axisKey) => {
    const key = String(axisKey || "").trim();
    const sourceColumn = columnForAxis(key).trim();
    if (!key || !sourceColumn) return null;
    const dedupeKey = canonicalFieldKey(key);
    if (seen.has(dedupeKey)) return null;
    seen.add(dedupeKey);
    return { axisKey: key, sourceColumn };
  }).filter(Boolean);
}

export function extraFieldDefs(config) {
  if (!Array.isArray(config.extraFields)) return [];
  const seen = new Set();
  return config.extraFields.map((extra) => {
    const alias = extra && typeof extra.alias === "string" ? extra.alias.trim() : "";
    const column = extra && typeof extra.column === "string" ? extra.column.trim() : alias;
    if (!alias) return null;
    const key = alias.toLowerCase();
    if (seen.has(key)) return null;
    seen.add(key);
    return { alias, column };
  }).filter(Boolean);
}

export function dimensionFieldDefs(groupCols, budgetAxisDefs, config = {}) {
  const defs = [];
  const seen = new Set();
  const add = (sourceColumn, label) => {
    const source = String(sourceColumn || "").trim();
    if (!source) return;
    const key = canonicalFieldKey(source);
    if (seen.has(key)) return;
    seen.add(key);
    defs.push({ sourceColumn: source, label: label || friendlyFieldLabel(source, config) });
  };
  groupCols.forEach((col) => add(col, friendlyFieldLabel(col, config)));
  budgetAxisDefs.forEach((def) => {
    const axisLabel = groupFieldLabel(def.axisKey);
    const sourceLabel = friendlyFieldLabel(def.sourceColumn, config);
    add(def.sourceColumn, axisLabel && axisLabel !== sourceLabel ? `${axisLabel} (${sourceLabel})` : sourceLabel);
  });
  return defs;
}

export function extraInputLabel(alias) {
  const key = String(alias || "").toLowerCase();
  if (key === SUPPLIER_ALIAS) return "Fournisseur";
  if (key === COMMANDE_LINK_ALIAS) return "Commande liée (optionnel)";
  return alias;
}

export function buildGroupKey(groupCols, valueOf) {
  if (groupCols.length === 0) return "";
  return groupCols.map((col) => `${groupFieldLabel(col)}=${String(valueOf(col) ?? "").trim()}`).join("|");
}

export function buildBudgetAxisKey(axisDefs, valueOf) {
  if (axisDefs.length === 0) return undefined;
  const hasValue = axisDefs.some((def) => String(valueOf(def.sourceColumn) ?? "").trim() !== "");
  if (!hasValue) return undefined;
  return axisDefs.map((def) => `${groupFieldLabel(def.axisKey)}=${String(valueOf(def.sourceColumn) ?? "").trim()}`).join("|");
}
