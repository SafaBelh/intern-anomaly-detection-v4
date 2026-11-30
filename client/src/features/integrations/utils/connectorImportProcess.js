import { asArray } from "./connectorImportHelpers";
import { normalizeConnectorConfig } from "./connectorImportNormalization";
import { parseConnectorConfig } from "./connectorImportParsing";
import { validateConnectorConfig } from "./connectorImportValidation";

export function processConnectorImport(raw, opts = {}) {
  const parsed = parseConnectorConfig(raw);
  if (!parsed.ok) {
    return { stage: "parse", ok: false, parseError: parsed.error, validation: null, normalized: null };
  }
  const validation = validateConnectorConfig(parsed.value, opts);
  const normalized = validation.ok ? normalizeConnectorConfig(parsed.value) : null;
  return { stage: "validate", ok: validation.ok, parseError: null, jsonc: parsed.jsonc, config: parsed.value, validation, normalized };
}

export function summarizeConfig(config = {}) {
  const identity = config.identity || {};
  const conn = config.connection || {};
  const pipelineKeys = Object.keys(config.pipelines || {}).filter((key) => config.pipelines[key]?.enabled !== false);
  return {
    name: identity.name || "—",
    connectorType: identity.connectorType || "ERP",
    authType: identity.authType || "NONE",
    connectionType: conn.type || "jdbc",
    jdbcUrl: conn.jdbcUrl || "",
    hasPassword: !!conn.jdbcPassword,
    tables: asArray(config.schema?.tables).length,
    pipelines: pipelineKeys,
    axes: asArray(config.budget?.axes).length,
    tenants: asArray(config.tenants).length,
  };
}
