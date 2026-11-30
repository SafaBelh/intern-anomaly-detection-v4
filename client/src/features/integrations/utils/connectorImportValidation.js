import { asArray, columnSetFor, isSafeSqlIdentifier, tableColumns, tableNameSet } from "./connectorImportHelpers";
import { normalizeConnectorConfig } from "./connectorImportNormalization";

const CONNECTOR_TYPES = new Set(["ERP", "DATA_SOURCE", "ACCOUNTING"]);
const AUTH_TYPES = new Set(["NONE", "BASIC", "API_KEY", "OAUTH2", "JWT_SIGNED", "JWT_PUBLIC_KEY", "SAML"]);
const CONNECTION_TYPES = new Set(["jdbc", "api", "csv"]);
const STANDARD_PIPELINES = new Set(["facture", "commande"]);
const CONTRACT_ROLES = ["key", "date", "amount", "status"];

function validationReport() {
  const errors = [];
  const warnings = [];
  const missing = [];
  return {
    errors,
    warnings,
    missing,
    err: (stage, path, message) => errors.push({ stage, path, message }),
    warn: (stage, path, message) => warnings.push({ stage, path, message }),
    miss: (stage, path, message) => {
      missing.push({ stage, path, message });
      errors.push({ stage, path, message });
    },
  };
}

function validationResult(report) {
  return { ok: report.errors.length === 0, errors: report.errors, warnings: report.warnings, missing: report.missing };
}

function validateIdentity(config, report) {
  const identity = config.identity || {};
  if (!identity.name || !String(identity.name).trim()) report.miss("identity", "identity.name", "Le nom du connecteur est requis.");
  if (!identity.connectorType) report.warn("identity", "identity.connectorType", "Type de connecteur absent — « ERP » sera utilisé par défaut.");
  else if (!CONNECTOR_TYPES.has(identity.connectorType)) report.warn("identity", "identity.connectorType", `Type « ${identity.connectorType} » inhabituel.`);
  if (identity.authType && !AUTH_TYPES.has(identity.authType)) {
    report.warn("identity", "identity.authType", `Mode d'authentification « ${identity.authType} » non reconnu.`);
  }
}

function validateTenantMatching(config, report) {
  const tm = config.tenantMatching || {};
  if (!tm.platformTenantField) report.warn("platformTenant", "tenantMatching.platformTenantField", "Champ de correspondance tenant plateforme non défini.");
  if (tm.externalTenantIdColumn && !isSafeSqlIdentifier(tm.externalTenantIdColumn)) {
    report.err("externalTenant", "tenantMatching.externalTenantIdColumn", `Identifiant SQL non sûr : « ${tm.externalTenantIdColumn} ».`);
  }
}

function validateConnection(config, report) {
  const conn = config.connection || {};
  const connType = conn.type || "jdbc";
  if (!CONNECTION_TYPES.has(connType)) report.warn("connection", "connection.type", `Type de connexion « ${connType} » non reconnu.`);
  if (connType === "jdbc") {
    if (!conn.jdbcUrl || !String(conn.jdbcUrl).trim()) report.miss("connection", "connection.jdbcUrl", "URL JDBC requise pour une connexion JDBC.");
    else if (!String(conn.jdbcUrl).startsWith("jdbc:")) report.warn("connection", "connection.jdbcUrl", "L'URL JDBC ne commence pas par « jdbc: ».");
    if (!conn.jdbcUsername) report.warn("connection", "connection.jdbcUsername", "Utilisateur JDBC non renseigné.");
    if (!conn.jdbcPassword) report.warn("connection", "connection.jdbcPassword", "Mot de passe JDBC vide — autorisé, mais à compléter avant déploiement.");
  } else if (connType === "api" && !conn.apiEndpoint) {
    report.miss("connection", "connection.apiEndpoint", "Endpoint API requis pour une connexion API.");
  }
}

function validateTables(config, report) {
  const tables = asArray(config.schema?.tables);
  if (tables.length === 0) report.warn("tables", "schema.tables", "Aucune table déclarée — le schéma sera vide tant que la connexion n'est pas testée.");
  tables.forEach((table, index) => {
    if (!table?.name) {
      report.err("tables", `schema.tables[${index}].name`, "Nom de table manquant.");
      return;
    }
    if (!isSafeSqlIdentifier(table.name)) report.err("tables", `schema.tables[${index}].name`, `Identifiant SQL non sûr : « ${table.name} ».`);
    tableColumns(table).forEach((column) => {
      if (!isSafeSqlIdentifier(column)) report.err("tables", `schema.tables[${index}].columns`, `Colonne SQL non sûre : « ${column} » (table ${table.name}).`);
    });
  });
}

function validateRelations(config, knownTables, report) {
  asArray(config.schema?.relations).forEach((relation, index) => {
    const path = `schema.relations[${index}]`;
    if (!relation?.from || !relation?.to) {
      report.warn("relations", path, "Relation incomplète (from/to manquant).");
      return;
    }
    if (knownTables.size && !knownTables.has(relation.from)) report.warn("relations", `${path}.from`, `Table « ${relation.from} » absente du schéma (relation mismatch).`);
    if (knownTables.size && !knownTables.has(relation.to)) report.warn("relations", `${path}.to`, `Table « ${relation.to} » absente du schéma (relation mismatch).`);
  });
}

function validatePipelineHeader(key, pipeline, customIds, report) {
  if (!pipeline || typeof pipeline !== "object") {
    report.warn("pipelines", `pipelines.${key}`, "Pipeline ignoré (format invalide).");
    return false;
  }
  if (!STANDARD_PIPELINES.has(key) && !customIds.has(key)) {
    report.warn("pipelines", `pipelines.${key}`, `Type de pipeline « ${key} » non supporté (attendu: facture, commande, ou un id de customPipelines).`);
  }
  return pipeline.enabled !== false;
}

function validateContractPipeline(key, pipeline, report) {
  const roles = pipeline.roles && typeof pipeline.roles === "object" ? pipeline.roles : {};
  for (const role of CONTRACT_ROLES) {
    if (!roles[role]) report.warn("pipelines", `pipelines.${key}.roles.${role}`, `Pipeline « ${key} » : rôle « ${role} » non assigné — à cliquer dans l'atelier SQL.`);
  }
  if (roles.status && !(pipeline.statusMap && Object.keys(pipeline.statusMap).length)) {
    report.warn("pipelines", `pipelines.${key}.statusMap`, `Pipeline « ${key} » : classez les valeurs de statut (Provisoire/Final/Rejeté).`);
  }
  if (asArray(pipeline.groupBy || pipeline.groupByCols).filter(Boolean).length === 0) {
    report.warn("groupBy", `pipelines.${key}.groupBy`, `Pipeline « ${key} » : indiquez au moins une dimension de regroupement.`);
  }
}

function validateSourceTables(key, pipeline, knownTables, report) {
  const sourceTables = asArray(pipeline.sourceTables || pipeline.tables);
  if (sourceTables.length === 0) report.err("pipelines", `pipelines.${key}.sourceTables`, `Pipeline « ${key} » : au moins une table source est requise.`);
  sourceTables.forEach((tableName) => {
    if (!isSafeSqlIdentifier(tableName)) report.err("pipelines", `pipelines.${key}.sourceTables`, `Table « ${tableName} » non sûre (pipeline ${key}).`);
    else if (knownTables.size && !knownTables.has(tableName)) report.warn("pipelines", `pipelines.${key}.sourceTables`, `Table « ${tableName} » absente du schéma (pipeline ${key}).`);
  });
}

function validateFieldMappings(key, pipeline, report) {
  const fieldMappings = pipeline.fieldMappings || {};
  if (!fieldMappings.date) report.warn("pipelines", `pipelines.${key}.fieldMappings.date`, `Pipeline « ${key} » : champ « date » non mappé.`);
  if (!fieldMappings.amount) report.warn("pipelines", `pipelines.${key}.fieldMappings.amount`, `Pipeline « ${key} » : champ « amount » non mappé.`);
  asArray(pipeline.groupBy || pipeline.groupByCols).forEach((group) => {
    if (typeof group !== "string" || !group.trim()) report.warn("groupBy", `pipelines.${key}.groupBy`, `Champ de regroupement vide (pipeline ${key}).`);
  });
}

function validateJoins(key, pipeline, report) {
  asArray(pipeline.joins).forEach((join, joinIndex) => {
    const on = join?.on || join?.condition;
    const tableName = join?.table || join?.toAlias;
    if (!tableName) report.warn("relations", `pipelines.${key}.joins[${joinIndex}]`, `Jointure sans table cible (pipeline ${key}).`);
    if (!on) report.warn("relations", `pipelines.${key}.joins[${joinIndex}]`, `Jointure sans condition (pipeline ${key}).`);
  });
}

function validateTolerance(key, pipeline, report) {
  if (!pipeline.tolerance) return;
  const tolerancePct = pipeline.tolerance.tolerancePct;
  const kFactor = pipeline.tolerance.kFactor;
  if (tolerancePct != null && (typeof tolerancePct !== "number" || tolerancePct < 0 || tolerancePct > 100)) report.warn("tolerance", `pipelines.${key}.tolerance.tolerancePct`, "tolerancePct doit être un nombre entre 0 et 100.");
  if (kFactor != null && (typeof kFactor !== "number" || kFactor <= 0 || kFactor > 20)) report.warn("tolerance", `pipelines.${key}.tolerance.kFactor`, "kFactor doit être un nombre raisonnable (0–20).");
}

function validatePipeline(key, pipeline, customIds, knownTables, report) {
  if (!validatePipelineHeader(key, pipeline, customIds, report)) return;
  if (pipeline.importStartDate && pipeline.importEndDate && pipeline.importStartDate > pipeline.importEndDate) {
    report.err("pipelines", `pipelines.${key}.importEndDate`, `Pipeline « ${key} » : la date de début d'import doit être antérieure ou égale à la date de fin.`);
  }
  if (pipeline.adapterSql && String(pipeline.adapterSql).trim()) {
    validateContractPipeline(key, pipeline, report);
    return;
  }
  validateSourceTables(key, pipeline, knownTables, report);
  validateFieldMappings(key, pipeline, report);
  validateJoins(key, pipeline, report);
  validateTolerance(key, pipeline, report);
}

function validatePipelines(config, knownTables, report) {
  const pipelines = config.pipelines || {};
  const customIds = new Set(asArray(config.customPipelines).map((custom) => custom?.id).filter(Boolean));
  const enabledKeys = Object.keys(pipelines).filter((key) => pipelines[key] && pipelines[key].enabled !== false);
  if (enabledKeys.length === 0) report.warn("pipelines", "pipelines", "Aucun pipeline activé.");
  Object.entries(pipelines).forEach(([key, pipeline]) => validatePipeline(key, pipeline, customIds, knownTables, report));
}

function validateBudgetSource(budgetSource, knownTables, report) {
  if (!budgetSource.table) report.miss("budgetSource", "budget.budgetSource.table", "Table source budget requise.");
  else if (!isSafeSqlIdentifier(budgetSource.table)) report.err("budgetSource", "budget.budgetSource.table", `Table budget non sûre : « ${budgetSource.table} ».`);
  else if (knownTables.size && !knownTables.has(budgetSource.table)) report.warn("budgetSource", "budget.budgetSource.table", `Table budget « ${budgetSource.table} » absente du schéma.`);
  if (!budgetSource.allocatedAmountColumn) report.miss("budgetSource", "budget.budgetSource.allocatedAmountColumn", "Colonne du montant alloué requise.");
}

function validateBudgetAxes(config, budget, budgetSource, report) {
  const budgetCols = budgetSource.table ? columnSetFor(config, budgetSource.table) : new Set();
  asArray(budget.axes).forEach((axis, index) => {
    if (!axis?.key) {
      report.err("budgetAxes", `budget.axes[${index}].key`, "Clé d'axe budgétaire manquante.");
      return;
    }
    const budgetColumn = axis.budgetColumn || axis.key;
    if (!isSafeSqlIdentifier(budgetColumn)) report.err("budgetAxes", `budget.axes[${index}].budgetColumn`, `Colonne d'axe non sûre : « ${budgetColumn} ».`);
    else if (budgetCols.size && !budgetCols.has(budgetColumn)) report.warn("budgetAxes", `budget.axes[${index}].budgetColumn`, `Colonne d'axe « ${budgetColumn} » absente de la table budget (budget axis mismatch).`);
  });
}

function validateBudget(config, knownTables, report) {
  const budget = config.budget;
  if (!budget || budget.enabled === false) return;

  const budgetSource = budget.budgetSource || {};
  const budgetContract = budgetSource.adapterSql && String(budgetSource.adapterSql).trim();
  if (!budgetContract) validateBudgetSource(budgetSource, knownTables, report);
  const fiscalYearStartMonth = budgetSource.fiscalYearStartMonth;
  if (fiscalYearStartMonth != null && (typeof fiscalYearStartMonth !== "number" || fiscalYearStartMonth < 1 || fiscalYearStartMonth > 12)) report.warn("budgetSource", "budget.budgetSource.fiscalYearStartMonth", "Le mois de début d'exercice doit être entre 1 et 12.");
  validateBudgetAxes(config, budget, budgetSource, report);
  if (asArray(budget.consumptionSources).length > 0) {
    report.warn("budgetConsumption", "budget.consumptionSources", "Les sources de consommation importées seront ignorées : le budget lit les Documents par record_type/is_final.");
  }
}

function validateTenants(config, knownPlatformTenantIds, report) {
  asArray(config.tenants).forEach((tenantConfig, index) => {
    const tenant = typeof tenantConfig === "string" ? { externalTenantId: tenantConfig } : tenantConfig;
    const externalId = tenant.externalTenantId || tenant.id;
    if (!externalId) report.warn("externalTenant", `tenants[${index}].externalTenantId`, "Tenant ERP sans identifiant externe.");
    if (tenant.platformTenantId && Array.isArray(knownPlatformTenantIds) && !knownPlatformTenantIds.includes(tenant.platformTenantId)) {
      report.warn("platformTenant", `tenants[${index}].platformTenantId`, `Tenant plateforme « ${tenant.platformTenantId} » introuvable.`);
    }
    if (tenant.storageMode && !["shared", "isolated"].includes(tenant.storageMode)) {
      report.warn("externalTenant", `tenants[${index}].storageMode`, `storageMode « ${tenant.storageMode} » non reconnu (shared|isolated).`);
    }
  });
}

function validateWizardCompatibility(config, report) {
  try {
    normalizeConnectorConfig(config);
  } catch (error) {
    report.err("wizard", "$", "Configuration incompatible avec le wizard : " + (error?.message || error));
  }
}

export function validateConnectorConfig(config, { knownPlatformTenantIds = null } = {}) {
  const report = validationReport();

  if (!config || typeof config !== "object" || Array.isArray(config)) {
    report.err("syntax", "$", "La configuration racine doit être un objet JSON.");
    return validationResult(report);
  }

  validateIdentity(config, report);
  validateTenantMatching(config, report);
  validateConnection(config, report);
  validateTables(config, report);
  const knownTables = tableNameSet(config);
  validateRelations(config, knownTables, report);
  validatePipelines(config, knownTables, report);
  validateBudget(config, knownTables, report);
  validateTenants(config, knownPlatformTenantIds, report);
  validateWizardCompatibility(config, report);
  return validationResult(report);
}
