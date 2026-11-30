import { resolveEndpoint } from "../runtime/runtimeConfig.js";

export async function apiFetch(element, path, options = {}) {
  if (!element.token) throw new Error("Missing ERP-signed widget JWT.");
  const response = await fetch(`${resolveEndpoint(element)}${path}`, {
    ...options,
    headers: {
      "Content-Type": "application/json",
      Authorization: `Bearer ${element.token}`,
      ...options.headers,
    },
  });

  if (!response.ok) {
    let message = `HTTP ${response.status}`;
    try {
      const payload = await response.json();
      message = payload?.message || payload?.error || message;
    } catch {
      // Keep the HTTP status when the backend did not send JSON.
    }
    throw new Error(message);
  }

  return response.status === 204 ? null : response.json();
}
