// Standalone-pipeline JSON preset: parse + validate a ready pipeline config so the create
// form opens fully pre-filled — the same "import a ready JSON, everything is filled" flow the
// ERP connector assistant offers, but for a single standalone pipeline.
//
// The imported object is fed straight in as the form's `savedConfig`, so its shape mirrors what
// the form reads: `connection.*` (usePipelineSourceConfig), `adapterSql` + `roles`/`fieldMappings`
// + `groupByCols` (hydrateAdapterState), and `detection`/`statusWorkflow`/`schedule`/`recordType`
// (the controller). No hard-coded column names here — every role/column comes from the JSON.

const REQUIRED_ROLES = [
  ["date", "Rôle Date manquant (roles.date) — la colonne date du résultat."],
  ["amount", "Rôle Montant manquant (roles.amount) — la colonne montant du résultat."],
  ["key", "Rôle Clé source manquant (roles.key) — la colonne identifiant de ligne."],
];

/** A blank, documented preset the user can download, fill and re-import. */
export function pipelineTemplateString() {
  const template = {
    name: "Mon pipeline",
    recordType: "INVOICE",
    description: "",
    enabledChecks: ["AMOUNT", "MISSING", "DUPLICATE", "VOLUME", "TOO_MANY"],
    connection: {
      type: "jdbc",
      jdbcDriver: "PostgreSQL",
      jdbcUrl: "jdbc:postgresql://host:5432/base",
      jdbcUser: "user",
      jdbcPass: "",
    },
    adapterSql: "select ... from ...",
    roles: { key: "", date: "", amount: "", status: "", tenant: "" },
    fieldMappings: { date: "", amount: "", status: "" },
    sourceKeyColumn: "",
    importStatusColumn: "",
    groupByCols: [],
    statusWorkflow: { provisionalStatuses: ["Reçu", "En attente"], finalStatuses: ["Comptabilisé", "Validé"] },
    detection: { tolerancePct: 10, toleranceDays: 10, kFactor: 3 },
    schedule: { scheduleMode: "MANUAL", cronExpression: "0 0 2 * * ?", intervalMinutes: 15 },
    importStartDate: "",
    importEndDate: "",
  };
  return JSON.stringify(template, null, 2);
}

// Roles are the source of truth in the form; mirror them into fieldMappings/sourceKeyColumn/
// importStatusColumn so hydrateAdapterState rebuilds the exact same adapter state on reopen.
function normalizePreset(config) {
  const roles = { ...config.roles };
  const fieldMappings = {
    date: roles.date || config.fieldMappings?.date || "",
    amount: roles.amount || config.fieldMappings?.amount || "",
    status: roles.status || config.fieldMappings?.status || "",
  };
  return {
    ...config,
    roles,
    fieldMappings,
    sourceKeyColumn: config.sourceKeyColumn || roles.key || "",
    importStatusColumn: config.importStatusColumn || roles.status || "",
    groupByCols: Array.isArray(config.groupByCols) ? config.groupByCols : [],
  };
}

function parsePreset(text) {
  try {
    const config = JSON.parse(text);
    if (!config || typeof config !== "object" || Array.isArray(config)) {
      return { ok: false, parseError: "Le JSON doit être un objet de configuration." };
    }
    return { ok: true, config };
  } catch (e) {
    return { ok: false, parseError: e.message };
  }
}

function validateConnection(config, errors, warnings) {
  const conn = config.connection || {};
  const type = String(conn.type || "").toLowerCase();
  if (!type) {
    errors.push({ field: "connection.type", message: "Type de connexion requis (jdbc / api / csv)." });
  }
  if (type === "jdbc") {
    if (!conn.jdbcUrl?.trim()) errors.push({ field: "connection.jdbcUrl", message: "URL JDBC requise." });
    if (!conn.jdbcUser?.trim()) errors.push({ field: "connection.jdbcUser", message: "Utilisateur SQL requis." });
    if (!conn.jdbcPass?.trim()) warnings.push({ field: "connection.jdbcPass", message: "Mot de passe vide — à compléter dans le formulaire." });
  } else if (type === "api" && !conn.apiUrl?.trim()) {
    errors.push({ field: "connection.apiUrl", message: "URL de l'API requise." });
  }
  return type;
}

function validateAdapterContract(config, errors, warnings) {
  if (!config.adapterSql?.trim()) {
    errors.push({ field: "adapterSql", message: "Requête SQL de l'adaptateur requise." });
  }
  const roles = config.roles || {};
  for (const [role, message] of REQUIRED_ROLES) {
    if (!roles[role]) errors.push({ field: `roles.${role}`, message });
  }
  if (!roles.status) warnings.push({ field: "roles.status", message: "Aucun rôle Statut — tous les documents seront traités comme finaux." });
  if (!Array.isArray(config.groupByCols) || config.groupByCols.length === 0) {
    warnings.push({ field: "groupByCols", message: "Aucune dimension de regroupement — les séries seront globales." });
  }
  return roles;
}

/**
 * @returns {{ ok, stage, parseError?, errors, warnings, config?, summary? }}
 * stage "parse" = invalid JSON; stage "validate" = parsed but missing/invalid fields.
 */
export function processPipelineImport(text) {
  const parsed = parsePreset(text);
  if (!parsed.ok) return { ok: false, stage: "parse", parseError: parsed.parseError, errors: [], warnings: [] };

  const config = parsed.config;
  const errors = [];
  const warnings = [];

  if (!config.name || String(config.name).trim().length < 2) {
    errors.push({ field: "name", message: "Nom du pipeline requis (au moins 2 caractères)." });
  }

  const type = validateConnection(config, errors, warnings);
  const roles = validateAdapterContract(config, errors, warnings);

  if (errors.length > 0) {
    return { ok: false, stage: "validate", errors, warnings };
  }

  const normalized = normalizePreset(config);
  return {
    ok: true,
    stage: "validate",
    errors,
    warnings,
    config: normalized,
    summary: {
      name: String(config.name).trim(),
      connType: type,
      recordType: config.recordType || "INVOICE",
      roles,
      groupBy: config.groupByCols || [],
    },
  };
}
