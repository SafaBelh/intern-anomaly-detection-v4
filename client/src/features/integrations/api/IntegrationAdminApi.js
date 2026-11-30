import { apiClient, getErrorMessage } from "@/shared/api/apiClient";

async function requestData(method, url, payload) {
  try {
    const response = await apiClient.request({
      method,
      url,
      params: method === "GET" ? payload : undefined,
      data: method === "GET" ? undefined : payload,
    });
    return response.data;
  } catch (error) {
    error.message = getErrorMessage(error);
    throw error;
  }
}

export function getAdminConnectors(params) {
  return requestData("GET", "/admin/connectors", params);
}

export function createAdminConnector(payload) {
  return requestData("POST", "/admin/connectors", payload);
}

export function updateAdminConnector(connectorId, payload) {
  return requestData("PUT", `/admin/connectors/${connectorId}`, payload);
}

export function deleteAdminConnector(connectorId) {
  return requestData("DELETE", `/admin/connectors/${connectorId}`);
}

export function previewConnectorConnection(connectorId, payload) {
  return connectorId
    ? requestData("POST", `/admin/connectors/${connectorId}/preview-connection`, payload)
    : requestData("POST", "/admin/connectors/preview-connection", payload);
}

// Lazy discovery phase 1 — table NAMES only (cheap on large sources). Populates the
// table-selection checklist without describing every table's columns.
export function listConnectorTables(connectorId, payload) {
  return connectorId
    ? requestData("GET", `/admin/connectors/${connectorId}/tables`)
    : requestData("POST", "/admin/connectors/tables", payload);
}

// Lazy discovery phase 2 — describe ONLY the selected tables (columns + relations).
export function describeConnectorTables(connectorId, payload, tables) {
  return connectorId
    ? requestData("POST", `/admin/connectors/${connectorId}/describe`, { tables })
    : requestData("POST", "/admin/connectors/describe", { connector: payload, tables });
}

export function previewConnectorTable(connectorId, payload) {
  return requestData("POST", `/admin/connectors/${connectorId}/preview-table`, payload);
}

export function previewUnsavedConnectorTable(table, limit, payload) {
  return requestData("POST", `/admin/connectors/preview-table?table=${encodeURIComponent(table)}&limit=${limit}`, payload);
}

// Contract-adapter workbench: run the pasted SELECT (read-only, wrapped, bounded)
// against the wizard's connection and return output columns + sample rows.
export function previewAdapterSql(payload) {
  return requestData("POST", "/admin/connectors/adapter-preview", payload);
}

// Distinct values + counts of one output column of the pasted SELECT (status buckets).
export function adapterDistinctValues(payload) {
  return requestData("POST", "/admin/connectors/adapter-distinct", payload);
}

// Advanced grouping profiler: scores every candidate grouping combination against the
// real source data (ranked leaderboard + deep per-series stats for the focused combo).
export function profileGrouping(payload) {
  return requestData("POST", "/admin/connectors/profile-grouping", payload);
}

// Multi-database ERP: duplicate a configured connector for another database of the same
// ERP product — all config + tenant links copied, only name + connection change.
export function duplicateConnector(connectorId, payload) {
  return requestData("POST", `/admin/connectors/${connectorId}/duplicate`, payload);
}

// Propagate this connector's pipelines+budget config to its multi-DB family siblings.
export function syncConnectorFamily(connectorId) {
  return requestData("POST", `/admin/connectors/${connectorId}/sync-family`);
}

export function validateConnectorPipelines(connectorId) {
  return requestData("POST", `/admin/connectors/${connectorId}/validate-pipelines`);
}

export function getTenantActivationStatus(params) {
  return requestData("GET", "/admin/tenant-activations/status", params);
}
