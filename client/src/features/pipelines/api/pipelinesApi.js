import { apiClient, getErrorMessage } from "@/shared/api/apiClient";

async function requestData(method, url, payload) {
  try {
    const response = await apiClient.request({
      method,
      url,
      params: ["GET", "DELETE"].includes(method) ? payload : undefined,
      data: ["GET", "DELETE"].includes(method) ? undefined : payload,
    });
    return response.data;
  } catch (error) {
    error.message = getErrorMessage(error);
    throw error;
  }
}

export function getPipelines(params) {
  return requestData("GET", "/pipelines", params);
}

export function createPipeline(payload) {
  return requestData("POST", "/pipelines", payload);
}

export async function uploadPipelineCsv(pipelineId, file, params = {}) {
  const formData = new FormData();
  formData.append("file", file);
  try {
    const response = await apiClient.post(`/pipelines/${pipelineId}/preview/csv`, formData, {
      params,
    });
    return response.data;
  } catch (error) {
    error.message = getErrorMessage(error);
    throw error;
  }
}

export async function uploadPipelineCsvTable(pipelineId, alias, file, params = {}) {
  const formData = new FormData();
  formData.append("file", file);
  try {
    const response = await apiClient.post(`/pipelines/${pipelineId}/preview/csv-table`, formData, {
      params: { ...params, alias },
    });
    return response.data;
  } catch (error) {
    error.message = getErrorMessage(error);
    throw error;
  }
}

export function updatePipeline(pipelineId, payload) {
  return requestData("PUT", `/pipelines/${pipelineId}`, payload);
}

export function updatePipelineSettings(pipelineId, payload) {
  return requestData("PUT", `/pipelines/${pipelineId}/settings`, payload);
}

// Deep structural config edit (standalone only). The body IS the config that gets stored, so the
// admin-tenant impersonation rides as a query param (kept out of the persisted config JSON).
export async function saveStandalonePipelineConfig(pipelineId, config, params = {}) {
  try {
    const response = await apiClient.request({
      method: "PUT",
      url: `/pipelines/${pipelineId}/config`,
      data: config,
      params,
    });
    return response.data;
  } catch (error) {
    error.message = getErrorMessage(error);
    throw error;
  }
}

export async function deletePipeline(pipelineId, params) {
  try {
    return await requestData("DELETE", `/pipelines/${pipelineId}`, params);
  } catch (error) {
    const status = error?.response?.status;
    const text = String(error?.message || "");
    if (status === 405 || /request method.*delete|delete.*not supported/i.test(text)) {
      error.message = "Suppression non supportée par le backend en cours. Redémarrez le backend pour charger DELETE /pipelines/{id}.";
    } else if (status >= 500 && text === "Internal server error") {
      error.message = "Suppression impossible côté serveur. Vérifiez que le backend a été redémarré avec la route DELETE /pipelines/{id}.";
    }
    throw error;
  }
}

export function previewPipelineSourceConnection(payload) {
  return requestData("POST", "/pipelines/source/preview-connection", payload);
}

export function getPipelineSourceSchema(payload) {
  return requestData("POST", "/pipelines/source/schema", payload);
}

export function checkPipelineDocument(pipelineId, payload) {
  return requestData("POST", `/pipelines/${pipelineId}/documents/check`, payload);
}

export function confirmPipelineDocument(pipelineId, payload) {
  return requestData("POST", `/pipelines/${pipelineId}/documents/confirm`, payload);
}

export function getPipelineRuns(pipelineId, params) {
  return requestData("GET", `/pipelines/${pipelineId}/runs`, params);
}

export function getPipelineRunLogs(pipelineId, runId, params) {
  return requestData("GET", `/pipelines/${pipelineId}/runs/${runId}/logs`, params);
}

export function getPipelineSeries(pipelineId, params) {
  return requestData("GET", `/pipelines/${pipelineId}/series`, params);
}

export function updatePipelineSeriesConfig(pipelineId, seriesId, payload) {
  return requestData("PUT", `/pipelines/${pipelineId}/series/${seriesId}/config`, payload);
}
