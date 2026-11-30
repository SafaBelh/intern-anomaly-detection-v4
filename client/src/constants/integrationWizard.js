import {
  Calculator,
  Database,
  GitBranch,
  Layers,
  Plug,
  Sparkles,
  Tag,
} from "lucide-react";

export const PIPELINE_DEFS = {
  facture: {
    label: "Factures",
    color: "#D94F3D",
    Icon: Database,
    defaultGroupByCols: [],
    fixedFields: [
      { key: "date", label: "Date" },
      { key: "amount", label: "Montant" },
      { key: "status", label: "Statut" },
    ],
  },
  commande: {
    label: "Commandes",
    color: "#3B82F6",
    Icon: Layers,
    defaultGroupByCols: [],
    fixedFields: [
      { key: "date", label: "Date" },
      { key: "amount", label: "Montant" },
      { key: "status", label: "Statut" },
    ],
  },
};

export const PIPELINE_RECORD_TYPE_OPTIONS = [
  { value: "INVOICE", label: "Facture" },
  { value: "COMMANDE", label: "Commande" },
  { value: "RECEPTION", label: "Réception" },
  { value: "CONTRACT", label: "Contrat" },
  { value: "OTHER", label: "Autre" },
];

export const PIPELINE_ENABLED_CHECK_OPTIONS = [
  { value: "AMOUNT", label: "Montant" },
  { value: "MISSING", label: "Manquant" },
  { value: "DUPLICATE", label: "Doublon" },
  { value: "VOLUME", label: "Volume" },
  { value: "TOO_MANY", label: "Trop nombreux" },
];

export const DEFAULT_PIPELINE_ENABLED_CHECKS = PIPELINE_ENABLED_CHECK_OPTIONS.map(
  ({ value }) => value,
);

export function defaultRecordTypeForPipeline(kind, fallback = "INVOICE") {
  const normalized = String(kind || "").toLowerCase();
  if (["facture", "factures", "invoice", "invoices"].includes(normalized)) return "INVOICE";
  if (["commande", "commandes", "order", "orders", "cmd"].includes(normalized)) return "COMMANDE";
  return fallback;
}

export function normalizePipelineRecordType(value, kind, fallback = "INVOICE") {
  const allowed = new Set(PIPELINE_RECORD_TYPE_OPTIONS.map((option) => option.value));
  const normalized = String(value || "").toUpperCase();
  return allowed.has(normalized) ? normalized : defaultRecordTypeForPipeline(kind, fallback);
}

export function normalizePipelineEnabledChecks(value) {
  if (!Array.isArray(value)) return [...DEFAULT_PIPELINE_ENABLED_CHECKS];
  const allowed = new Set(DEFAULT_PIPELINE_ENABLED_CHECKS);
  return value.map((item) => String(item).toUpperCase()).filter((item) => allowed.has(item));
}

export const TABLE_PALETTE = [
  { fill: "#D94F3D", light: "#fca5a5", dark: "#b33b2d" },
  { fill: "#3B82F6", light: "#93c5fd", dark: "#1d4ed8" },
  { fill: "#22C55E", light: "#86efac", dark: "#15803d" },
  { fill: "#F59E0B", light: "#fcd34d", dark: "#b45309" },
  { fill: "#8B5CF6", light: "#c4b5fd", dark: "#6d28d9" },
];
export const CUSTOM_PIPELINE_COLORS = ["#8B5CF6", "#14B8A6", "#F97316", "#EC4899"];

export const WIZARD_STEPS = [
  { id: 1, label: "Identité", Icon: Tag },
  { id: 2, label: "Connexion", Icon: Plug },
  { id: 3, label: "Pipelines", Icon: GitBranch },
  { id: 4, label: "Budget", Icon: Calculator },
  { id: 5, label: "Tenants", Icon: Layers },
  { id: 6, label: "Aperçu", Icon: Sparkles },
  { id: 7, label: "Résumé", Icon: Database },
];

export function inferColType(name = "") {
  const value = String(name).toLowerCase();
  if (value.includes("date")) return "date";
  if (value.includes("amount") || value.includes("montant") || value.includes("total"))
    return "number";
  if (value.includes("id") || value.includes("ref")) return "id";
  return "string";
}

export function normalizeTableName(name = "") {
  return String(name)
    .trim()
    .replace(/\W/g, "_")
    .replace(/_+/g, "_")
    .toUpperCase();
}

export function buildCsvSchema(files = []) {
  return {
    tables: files.map((file) => ({
      name: normalizeTableName(file.tableName || file.name || "CSV_TABLE"),
      cols: file.cols || file.columns || [],
      rowCount: file.rowCount || 0,
    })),
    rels: [],
  };
}

export function buildApiSchema(resources = []) {
  return {
    tables: resources.map((resource) => ({
      name: normalizeTableName(resource.name || resource.path || "API_RESOURCE"),
      cols: resource.cols || [],
      rowCount: resource.rowCount || 0,
    })),
    rels: [],
  };
}

export function inferSchemaRelations(tables = [], existingRels = []) {
  const tableMap = new Map(
    tables.map((table) => [String(table.name), new Set((table.cols || []).map(String))]),
  );
  const tableNames = [...tableMap.keys()];
  const existingKeys = new Set(
    (existingRels || []).map((rel) => `${rel.from}:${rel.to}:${rel.col}`),
  );
  const inferred = [...(existingRels || [])];
  const knownTargets = {
    supplier_code: "suppliers",
    category_code: "categories",
    facture_id: "factures",
    ligne_budgetaire: "budgets",
    budget_id: "budgets",
    tenant_id: null,
  };
  const findTarget = (from, col) => {
    const lower = String(col).toLowerCase();
    const known = knownTargets[lower];
    if (known) return tableNames.find((name) => name.toLowerCase() === known && name !== from);
    if (!lower.endsWith("_id") && !lower.endsWith("_code")) return null;
    const base = lower.replace(/_(id|code)$/, "");
    return tableNames.find((name) => {
      const normalized = name.toLowerCase();
      return (
        name !== from &&
        (normalized === base || normalized === `${base}s` || normalized.includes(base))
      );
    });
  };
  const add = (from, to, col, toCol = col, source = "ui_inferred") => {
    if (!from || !to || from === to || !col) return;
    const key = `${from}:${to}:${col}`;
    if (existingKeys.has(key)) return;
    existingKeys.add(key);
    inferred.push({ from, to, col, toCol, type: "N:1", source });
  };
  for (const [from, cols] of tableMap.entries()) {
    for (const col of cols) {
      const target = findTarget(from, col);
      if (target && tableMap.get(target)?.has(col)) add(from, target, col);
    }
  }
  return inferred;
}

export const CSV_SOURCE_PRESETS = [];
export const DEFAULT_API_RESOURCE = {
  name: "resource",
  path: "/api/resource",
  cols: ["id", "date", "amount", "status"],
  rowCount: 0,
};
export const INTEGRATION_CATEGORIES = [
  { id: "all", label: "Tout" },
  { id: "erp", label: "ERP" },
];
export const INTEGRATION_CONNECTION_TYPES = [
  { id: "jdbc", label: "JDBC", icon: "Database", desc: "Base SQL directe" },
  { id: "api", label: "API REST", icon: "Network", desc: "Endpoint HTTP" },
  { id: "csv", label: "CSV", icon: "Layers", desc: "Import fichier" },
];
export const INTEGRATION_REPORT_FALLBACK_TENANTS = [];

// Tenant import format. `id` is the ERP-side tenant id (the external id used to scope imports and
// widget tokens). Add `username`/`password` to auto-create the platform tenant on import (idempotent
// — an existing username is reused). Omit them to only link to a platform tenant that already exists.
// `label` is a friendly name; `password` must be ≥ 8 characters and is used once to create the login.
export const TENANT_JSON_IMPORT_TEMPLATE = {
  tenants: [
    { id: "tenant-erp-id-1", label: "Client A", username: "client_a", password: "change-me-8+" },
    { id: "tenant-erp-id-2", label: "Client B", username: "client_b", password: "change-me-8+" },
  ],
};
