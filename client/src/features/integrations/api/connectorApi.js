// Pure data transforms between the IntegrationsView connector-wizard state and the
// backend API. No React and no component state — just shape mapping. (The old
// localStorage mirror for the standalone widgets app was removed: the Widgets Studio
// now lives in this app and reads /admin/connectors directly.)
// Extracted from IntegrationsView so the view file stays focused on UI.

import { resolveIdentityColor } from "@/utils/stableColors";

// Reverse of preparePipelineTemplates: the wizard's PipelinesStep reads the supplier
// and commande-link columns from fieldMappings, but they are persisted as extraFields
// aliases ("supplier" / "commande_link"). Pull them back into fieldMappings so reopening
// a saved connector shows them — and, critically, so re-saving from the reopened wizard
// doesn't drop them (which would silently break the supplier analytics + engagé model).
const RESERVED_EXTRA_ALIASES = new Set(["supplier", "commande_link"]);

function aliasColumn(extras, alias) {
  return extras.find((extra) => extra && extra.alias === alias)?.column;
}

function hydrateExtraFieldMappings(fm, userFields, extras) {
  const knownKeys = new Set(userFields.filter((u) => u?.key).map((u) => u.key));
  for (const ex of extras) {
    if (!ex?.alias || RESERVED_EXTRA_ALIASES.has(ex.alias)) continue;
    if (!fm[ex.alias] && ex.column) fm[ex.alias] = ex.column;
    if (!knownKeys.has(ex.alias)) {
      userFields.push({ id: `gb_${ex.alias}`, key: ex.alias, label: ex.alias, type: "text", required: false });
      knownKeys.add(ex.alias);
    }
  }
}

function budgetAxisFromTemplate(pl) {
  if (Array.isArray(pl.budgetAxisCols) && pl.budgetAxisCols.length) return pl.budgetAxisCols;
  if (Array.isArray(pl.budgetAxis)) return pl.budgetAxis;
  return null;
}

function hydratePipelineTemplate(pl) {
  if (!pl || typeof pl !== "object") return pl;
  const fm = { ...pl.fieldMappings };
  const extras = Array.isArray(pl.extraFields) ? pl.extraFields : [];
  const supplier = aliasColumn(extras, "supplier");
  const commandeLink = aliasColumn(extras, "commande_link");
  if (supplier && !fm.supplier) fm.supplier = supplier;
  if (commandeLink && !fm.commandeLink) fm.commandeLink = commandeLink;

  const userFields = Array.isArray(pl.userFields) ? [...pl.userFields] : [];
  hydrateExtraFieldMappings(fm, userFields, extras);
  const budgetAxis = budgetAxisFromTemplate(pl);
  return { ...pl, fieldMappings: fm, userFields, ...(budgetAxis ? { budgetAxis } : {}) };
}

function hydratePipelineTemplatesFromApi(templates = {}) {
  const out = {};
  for (const [key, pl] of Object.entries(templates || {})) {
    out[key] = hydratePipelineTemplate(pl);
  }
  return out;
}

// The connector's selected tables aren't persisted as a top-level array; rebuild them
// from the union of every pipeline's source tables so the Tables/Exploration steps and
// the execution report show them after a reopen instead of "0 tables".
function reconstructSelectedTables(templates = {}) {
  const set = new Set();
  for (const pl of Object.values(templates || {})) {
    let tbls = [];
    if (Array.isArray(pl?.tables)) {
      tbls = pl.tables;
    } else if (Array.isArray(pl?.sourceTables)) {
      tbls = pl.sourceTables;
    }
    for (const t of tbls) if (t) set.add(t);
  }
  return [...set];
}

export function normalizeConnectorFromApi(connector = {}) {
  const pipelineTemplates = hydratePipelineTemplatesFromApi(
    connector.pipelineTemplates || (connector.pipelineTemplatesJson ? JSON.parse(connector.pipelineTemplatesJson) : {}),
  );
  const selectedTables = (Array.isArray(connector.selectedTables) && connector.selectedTables.length)
    ? connector.selectedTables
    : reconstructSelectedTables(pipelineTemplates);
  let connectionType = connector.connectionType;
  if (!connectionType) {
    if (connector.jdbcUrl) connectionType = "jdbc";
    else if (connector.apiEndpoint) connectionType = "api";
    else connectionType = "jdbc";
  }
  return {
    ...connector,
    category: "erp",
    type: connector.connectorType || connector.type || "ERP",
    connectorType: connector.connectorType || connector.type || "ERP",
    color: resolveIdentityColor(connector.color, connector.id, connector.name, connector.connectorType || connector.type),
    status: connector.status === "ACTIVE" ? "connected" : (connector.status || "connected"),
    connectionType,
    selectedTables,
    tableRoles: connector.tableRoles || {},
    budgetSourceTables: connector.budgetSourceTables || [],
    budgetFormula: connector.budgetFormula || [],
    budgetTemplate: connector.budgetTemplate || null,
    widgetConfig: connector.widgetConfig || null,
    customPipelines: connector.customPipelines || [],
    tenants: connector.tenants || [],
    pipelines: pipelineTemplates,
    pipelineTemplatesJson: JSON.stringify(pipelineTemplates || {}),
    // Hydrate the JWT auth fields so the public key + config survive reopen/edit.
    publicKey: connector.publicKey && connector.publicKey !== "N/A" ? connector.publicKey : "",
    issuer: connector.authConfig?.issuer || "",
    audience: connector.authConfig?.audience || "",
    kid: connector.authConfig?.kid || "",
    algorithm: connector.authConfig?.algorithm || "RS256",
  };
}

// The visual join builder stores joins as { type, table, on }. The backend
// query builder needs the canonical { type, toAlias, condition, fromAlias }.
// Emit both so the saved config is unambiguous and works on either reader.
function normalizePipelineTemplateJoins(templates = {}) {
  const out = {};
  for (const [key, pl] of Object.entries(templates || {})) {
    if (!pl || typeof pl !== "object") { out[key] = pl; continue; }
    const tbls = Array.isArray(pl.tables) ? pl.tables : [];
    const base = tbls.length ? tbls[0] : null;
    const joins = (pl.joins || []).map((j, idx) => ({
      ...j,
      type: j.type || "INNER",
      // Chained joins (A→B→C): the from-table is the one the user picked (j.from),
      // else the base. The backend uses the explicit ON, but fromAlias keeps the chain intent.
      fromAlias: j.from || j.fromAlias || base || null,
      // Positional fallback recovers the target table for configs saved with an
      // empty join.table by the earlier serialization bug (joins are ordered for tables[1..]).
      toAlias: j.toAlias || j.table || tbls[idx + 1] || null,
      condition: j.condition || j.on || null,
    }));
    out[key] = { ...pl, joins };
  }
  return out;
}

function normalizeBudgetTemplate(template) {
  if (!template) return template;
  return {
    ...template,
    consumptionSources: [],
    formula: { mode: "DEFAULT", includeOrders: false, includeFactures: true },
  };
}

// The backend's `tenantDefaults` is Map<String, TenantDefaultStatusDTO> (object
// values). The wizard's tenant-MATCHING metadata (platformTenantField, …) is a
// different concept with string values that happens to share the name — sending
// it as tenantDefaults makes Jackson fail. Only forward a genuine status map.
function sanitizeTenantDefaults(td) {
  if (!td || typeof td !== "object" || Array.isArray(td)) return undefined;
  const values = Object.values(td);
  if (values.length > 0 && values.every((v) => v && typeof v === "object")) return td;
  return undefined;
}

export function toConnectorApiPayload(connector = {}) {
  const pipelineTemplates = normalizePipelineTemplateJoins(connector.pipelineTemplates || connector.pipelines || {});
  return {
    id: connector.id,
    name: connector.name,
    connectorType: connector.connectorType || connector.type || "ERP",
    authType: connector.authType || "NONE",
    publicKey: connector.publicKey || "N/A",
    // JWT verification config (issuer/audience/kid/algorithm) for the ERP public key.
    authConfig: {
      issuer: connector.issuer || null,
      audience: connector.audience || null,
      kid: connector.kid || null,
      algorithm: connector.algorithm || "RS256",
    },
    color: resolveIdentityColor(connector.color, connector.id, connector.name),
    logo: connector.logo,
    description: connector.description,
    connectionType: connector.connectionType || "jdbc",
    jdbcUrl: connector.jdbcUrl,
    jdbcUsername: connector.jdbcUsername,
    jdbcPassword: connector.jdbcPassword,
    jdbcDriverClassName: connector.jdbcDriverClassName || "org.postgresql.Driver",
    apiEndpoint: connector.apiEndpoint,
    apiAuthHeader: connector.apiAuthHeader,
    apiAuthToken: connector.apiAuthToken,
    selectedTables: connector.selectedTables || [],
    tableRoles: connector.tableRoles || {},
    budgetSourceTables: connector.budgetSourceTables || [],
    budgetFormula: connector.budgetFormula || [],
    customPipelines: connector.customPipelines || [],
    tenants: connector.tenants || [],
    pipelineTemplates,
    budgetTemplate: normalizeBudgetTemplate(connector.budgetTemplate),
    widgetConfig: connector.widgetConfig,
    tenantDefaults: sanitizeTenantDefaults(connector.tenantDefaults),
    // Discovered schema FK relations → connector-level joins the backend can use
    // to reconstruct a pipeline's JOIN graph when per-pipeline joins are missing.
    // Only sent when relations were (re)discovered, so an edit that skips discovery
    // doesn't overwrite the stored relations (backend guards null = keep existing).
    ...((connector.schemaRels?.length) ? {
      schemaTables: (connector.selectedTables || []).map(n => ({ name: n, alias: String(n).toLowerCase() })),
      schemaJoins: connector.schemaRels
        .filter(r => r?.from && r?.to && r?.col)
        .map(r => ({ type: "LEFT", fromAlias: r.from, toAlias: r.to, condition: `${r.from}.${r.col} = ${r.to}.${r.toCol || r.col}` })),
    } : {}),
  };
}
