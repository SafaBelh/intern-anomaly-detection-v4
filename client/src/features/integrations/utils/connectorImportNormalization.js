import { buildDocumentTemplateFields } from "@/features/integrations/model/adapterWorkbenchModel";
import { asArray, tableColumns } from "./connectorImportHelpers";

const STD_PIPELINE = () => ({ enabled: true, tables: [], joins: [], conditions: [], fieldMappings: {}, extraFields: [], userFields: [], groupByCols: [] });

function qualifyMappings(fieldMappings, sourceTables, schemaTables) {
  if (!fieldMappings || typeof fieldMappings !== "object") return {};
  const tableCols = new Map((schemaTables || []).map((table) => [table.name, new Set(table.cols || [])]));
  const out = {};
  for (const [key, value] of Object.entries(fieldMappings)) {
    if (typeof value !== "string" || !value || value.includes(".")) { out[key] = value; continue; }
    const table = (sourceTables || []).find((tableName) => tableCols.get(tableName)?.has(value)) || (sourceTables || [])[0];
    out[key] = table ? `${table}.${value}` : value;
  }
  return out;
}

function adapterPipelineState(pipeline) {
  const roles = pipeline.roles && typeof pipeline.roles === "object" ? pipeline.roles : {};
  const dimLabels = pipeline.dimLabels && typeof pipeline.dimLabels === "object" ? pipeline.dimLabels : {};
  const groupByCols = asArray(pipeline.groupBy || pipeline.groupByCols).filter(Boolean);
  const budgetAxisCols = asArray(pipeline.budgetPointer || pipeline.budgetAxisCols).filter(Boolean);
  const adapterColumns = [...new Set([
    ...Object.values(roles),
    ...groupByCols,
    ...budgetAxisCols,
    ...Object.keys(dimLabels),
    ...asArray(pipeline.adapterColumns),
  ].filter(Boolean))];
  return {
    adapterSql: String(pipeline.adapterSql),
    adapterColumns,
    roles,
    statusMap: pipeline.statusMap && typeof pipeline.statusMap === "object" ? pipeline.statusMap : {},
    dimLabels,
    groupByCols,
    budgetAxisCols,
  };
}

function normalizeAdapterPipeline(pipeline, base) {
  const state = adapterPipelineState(pipeline);
  return {
    ...base,
    enabled: pipeline.enabled !== false,
    recordType: pipeline.recordType,
    enabledChecks: Array.isArray(pipeline.enabledChecks) ? pipeline.enabledChecks : undefined,
    importStartDate: pipeline.importStartDate || "",
    importEndDate: pipeline.importEndDate || "",
    ...state,
    ...buildDocumentTemplateFields(state),
    ...(pipeline.schedule ? { schedule: pipeline.schedule } : {}),
    ...(pipeline.tolerance ? { tolerance: pipeline.tolerance } : {}),
  };
}

function qualifyColumnForTables(value, tables, schemaTables) {
  if (typeof value !== "string" || !value || value.includes(".")) return value || "";
  const table = (tables || []).find((tableName) => {
    const schemaTable = (schemaTables || []).find((item) => item.name === tableName);
    return schemaTable && (schemaTable.cols || []).includes(value);
  }) || (tables || [])[0];
  return table ? `${table}.${value}` : value;
}

function normalizeTablePipeline(pipeline, base, tables, schemaTables) {
  const qualifyCol = (value) => qualifyColumnForTables(value, tables, schemaTables);
  return {
    ...base,
    enabled: pipeline.enabled !== false,
    recordType: pipeline.recordType,
    enabledChecks: Array.isArray(pipeline.enabledChecks) ? pipeline.enabledChecks : undefined,
    importStartDate: pipeline.importStartDate || "",
    importEndDate: pipeline.importEndDate || "",
    tables,
    joins: asArray(pipeline.joins).map((join) => ({
      type: join.type || "INNER",
      table: join.table || join.toAlias || "",
      on: join.on || join.condition || "",
      ...(join.fromAlias ? { fromAlias: join.fromAlias } : {}),
    })),
    conditions: asArray(pipeline.conditions),
    fieldMappings: qualifyMappings(pipeline.fieldMappings, tables, schemaTables),
    extraFields: asArray(pipeline.extraFields),
    userFields: asArray(pipeline.userFields),
    groupByCols: asArray(pipeline.groupBy || pipeline.groupByCols).filter(Boolean),
    tenantColumn: qualifyCol(pipeline.tenantColumn),
    sourceKeyColumn: qualifyCol(pipeline.sourceKeyColumn),
    provisionalStatuses: asArray(pipeline.provisionalStatuses),
    finalStatuses: asArray(pipeline.finalStatuses),
    importStatusColumn: pipeline.importStatusColumn || "",
    ...(pipeline.schedule ? { schedule: pipeline.schedule } : {}),
    ...(pipeline.budgetAxis ? { budgetAxis: pipeline.budgetAxis } : {}),
    ...(pipeline.tolerance ? { tolerance: pipeline.tolerance } : {}),
  };
}

function normalizePipeline(pipeline = {}, schemaTables = []) {
  const base = STD_PIPELINE();
  const tables = asArray(pipeline.sourceTables || pipeline.tables);

  if (pipeline.adapterSql && String(pipeline.adapterSql).trim()) {
    return normalizeAdapterPipeline(pipeline, base);
  }

  return normalizeTablePipeline(pipeline, base, tables, schemaTables);
}

function defaultBudgetTemplateLocal() {
  return {
    enabled: true,
    mode: "BY_AXES",
    budgetSource: { table: "", allocatedAmountColumn: "", dateMode: "NO_DATE", fiscalYearStartMonth: 1, fiscalSourceMode: "MANUAL", fiscalTable: "", fiscalStartColumn: "", fiscalEndColumn: "", fiscalTenantColumn: "", yearColumn: "", startDateColumn: "", endDateColumn: "", dateColumn: "", currencyColumn: "", labelColumn: "" },
    axes: [],
    consumptionSources: [],
    formula: { mode: "DEFAULT", includeOrders: false, includeFactures: true },
    forecast: { defaultTargetDateMode: "END_OF_YEAR", seasonalityMode: "SERIES", ignoredYears: [], ignoredYearNotes: {} },
    previewSettings: { limit: 50 },
  };
}

function normalizeBudget(budget) {
  if (!budget) return null;
  const template = defaultBudgetTemplateLocal();
  const out = {
    ...template,
    enabled: budget.enabled !== false,
    mode: budget.mode || template.mode,
    budgetSource: { ...template.budgetSource, ...budget.budgetSource },
    axes: asArray(budget.axes).map((axis) => ({ key: axis.key, label: axis.label || axis.key, budgetColumn: axis.budgetColumn || axis.key, type: axis.type || "string", sourceColumns: axis.sourceColumns && typeof axis.sourceColumns === "object" && !Array.isArray(axis.sourceColumns) ? axis.sourceColumns : {} })),
    formula: template.formula,
    forecast: { ...template.forecast, ...budget.forecast },
    previewSettings: { ...template.previewSettings, ...budget.previewSettings },
  };
  out.consumptionSources = [];
  return out;
}

function normalizeTenant(tenantConfig) {
  const tenant = typeof tenantConfig === "string" ? { externalTenantId: tenantConfig } : (tenantConfig || {});
  const id = tenant.externalTenantId || tenant.id || "";
  return {
    id,
    label: tenant.label || id,
    active: tenant.active === true,
    platformTenantId: tenant.platformTenantId || null,
    platformTenantName: tenant.platformTenantName || null,
    storageMode: tenant.storageMode === "isolated" ? "isolated" : "shared",
    database: {
      jdbcUrl: tenant.database?.jdbcUrl || tenant.jdbcUrl || "",
      jdbcUsername: tenant.database?.jdbcUsername || tenant.jdbcUsername || "",
      jdbcPassword: tenant.database?.jdbcPassword || tenant.jdbcPassword || "",
    },
  };
}

function importedSchema(config) {
  const tables = asArray(config.schema?.tables)
    .filter((table) => table?.name)
    .map((table) => ({ name: table.name, cols: tableColumns(table), rowCount: table.rowCount || 0 }));
  if (tables.length === 0) return null;
  const rels = asArray(config.schema?.relations)
    .filter((relation) => relation?.from && relation?.to)
    .map((relation) => ({ from: relation.from, to: relation.to, col: relation.fromColumn || relation.col, toCol: relation.toColumn || relation.toCol || relation.fromColumn || relation.col, type: relation.type || "N:1", source: "json_import" }));
  return { tables, rels };
}

export function normalizeConnectorConfig(config = {}) {
  const identity = config.identity || {};
  const auth = config.authentication || {};
  const conn = config.connection || {};
  const pipelinesIn = config.pipelines || {};
  const customPipelines = asArray(config.customPipelines).map((custom) => ({ id: custom.id, label: custom.label || custom.id, color: custom.color || "#8B5CF6" }));
  const schema = importedSchema(config);
  const schemaTables = schema?.tables || [];
  const pipelines = {};
  Object.entries(pipelinesIn).forEach(([key, pipeline]) => { pipelines[key] = normalizePipeline(pipeline, schemaTables); });

  const declaredSelected = asArray(config.tables?.selected);
  const tablesFromPipelines = [
    ...new Set(
      Object.values(pipelinesIn).flatMap((pipeline) => asArray(pipeline?.sourceTables || pipeline?.tables))
        .concat(asArray(config.budget?.budgetSource?.table))
        .filter(Boolean),
    ),
  ];
  let selectedTables = tablesFromPipelines;
  if (declaredSelected.length) selectedTables = declaredSelected;
  else if (schema) selectedTables = schema.tables.map((table) => table.name);
  const budgetTemplate = normalizeBudget(config.budget);
  const budgetSourceTables = budgetTemplate?.budgetSource?.table ? [budgetTemplate.budgetSource.table] : asArray(config.tables?.budgetSources);
  const tenantMatching = config.tenantMatching || {};

  return {
    name: identity.name || "",
    connectorType: identity.connectorType || "ERP",
    authType: identity.authType || "NONE",
    publicKey: auth.publicKey || "",
    issuer: auth.issuer || "",
    audience: auth.audience || "",
    kid: auth.kid || "",
    algorithm: auth.algorithm || "RS256",
    description: identity.description || "",
    color: identity.color || "#D94F3D",
    logo: identity.logo || "",
    connectionType: conn.type || "jdbc",
    jdbcUrl: conn.jdbcUrl || "",
    jdbcUsername: conn.jdbcUsername || "",
    jdbcPassword: conn.jdbcPassword || "",
    jdbcDriverClassName: conn.jdbcDriverClassName || "org.postgresql.Driver",
    apiEndpoint: conn.apiEndpoint || "",
    apiAuthToken: conn.apiAuthToken || "",
    apiResources: asArray(conn.apiResources),
    csvFiles: asArray(conn.csvFiles),
    selectedTables,
    tableRoles: config.tableRoles && typeof config.tableRoles === "object" ? config.tableRoles : {},
    pipelines,
    customPipelines,
    budgetSourceTables,
    budgetAmountCols: [],
    budgetFormula: [],
    budgetPreset: null,
    budgetAgg: "SUM",
    budgetTemplate,
    tenants: asArray(config.tenants).map((tenant) => normalizeTenant(tenant)),
    tenantDefaults: {
      platformTenantField: tenantMatching.platformTenantField || null,
      externalTenantIdColumn: tenantMatching.externalTenantIdColumn || null,
      externalTenantFilter: tenantMatching.externalTenantFilter || null,
    },
    widgetConfig: null,
    generatedData: {},
    __importSource: "assistant-json-import",
    __importedSchema: schema,
  };
}
