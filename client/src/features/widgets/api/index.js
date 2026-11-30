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

const toList = (page) => (Array.isArray(page) ? page : page?.content ?? []);

export const api = {
  getConnectors: () => requestData("GET", "/admin/connectors", { size: 200 }).then(toList),
  getConnectorWidgetConfig: (connectorId) => requestData("GET", `/admin/connectors/${connectorId}/widget-config`),
  updateConnectorWidgetConfig: (connectorId, config) => requestData("PUT", `/admin/connectors/${connectorId}/widget-config`, config),
};
