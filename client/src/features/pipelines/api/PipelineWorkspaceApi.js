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

export function parseCSV(text) {
  const lines = text.trim().split(/\r?\n/);
  if (lines.length < 2) throw new Error("CSV needs header + data rows.");
  const sep = lines[0].includes(";") ? ";" : ",";
  const headers = lines[0].split(sep).map((h) => h.trim().replace(/^"|"$/g, ""));
  const rows = [];
  for (let i = 1; i < lines.length; i++) {
    if (!lines[i].trim()) continue;
    const vals = lines[i].split(sep).map((v) => v.trim().replace(/^"|"$/g, ""));
    if (vals.length !== headers.length) continue;
    const row = {};
    headers.forEach((h, j) => { row[h] = vals[j]; });
    rows.push(row);
  }
  return { headers, rows };
}

export function downloadCSV(rows, filename) {
  if (!rows || rows.length === 0) return;
  const headers = Object.keys(rows[0]);
  const csv = [
    headers.join(","),
    ...rows.map((r) => headers.map((h) => JSON.stringify(r[h] ?? "")).join(",")),
  ].join("\n");
  const blob = new Blob([csv], { type: "text/csv" });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = filename;
  a.click();
  URL.revokeObjectURL(url);
}


export const wsStore = {
  config: { tolerance_pct: 10, tolerance_days: 10 },
  invoices: [],
  series: [],
  alerts: [],
  detectionRun: false,
  activePipelineId: null,
  // Tenant of the active pipeline — REQUIRED for engine admins: without it the
  // backend resolves the admin's own tenant and every list comes back empty.
  activeTenantId: null,
};

function pid() {
  const id = wsStore.activePipelineId;
  if (!id) throw new Error("No active pipeline set. Call wsStore.activePipelineId = pipelineId first.");
  return id;
}

/** Impersonation params: apiClient turns adminTenantId into the X-Tenant-ID header (admins only). */
function tparams(extra = {}) {
  return wsStore.activeTenantId ? { adminTenantId: wsStore.activeTenantId, ...extra } : { ...extra };
}

export const wsAPI = {
  previewCSV: async () => {
    const res = await requestData("POST", `/pipelines/${pid()}/preview/csv`);
    wsStore.invoices = res?.rows || [];
    return {
      headers: Object.keys(wsStore.invoices[0] || {}),
      sample: wsStore.invoices.slice(0, 5),
      row_count: wsStore.invoices.length,
    };
  },

  importCSV: async () => {
    const res = await requestData("POST", `/pipelines/${pid()}/import`);
    wsStore.series = [];
    wsStore.alerts = [];
    wsStore.detectionRun = false;
    return { ok: true, imported: res?.imported || 0 };
  },

  listSeries: async () => {
    const res = await requestData("GET", `/pipelines/${pid()}/series`, tparams({ size: 200 }));
    const series = res?.content || res || [];
    wsStore.series = series;
    return series.map((s) => ({
      id: s.id,
      name: s.displayName || s.name || `${s.supplier || s.budgetCode} · ${s.label || s.budgetLabel || ""}`,
      kind: s.kind,
      templateKey: s.templateKey,
      state: s.state,
      isCommandSeries: s.kind === "COMMANDE" || !!s.budgetCode,
      budgetCode: s.budgetCode || s.supplier,
      budgetLabel: s.budgetLabel || s.label,
      supplier: s.supplier,
      label: s.label,
      n: s.n || s.invoiceCount || 0,
      mu: s.mu || 0,
      sigma: s.sigma || 0,
      cv: s.cv || 0,
      flagged: s.flagged || s.cv > 0.25 || (s.n || 0) < 3,
      high_cv: s.cv > 0.25,
      low_volume: (s.n || 0) < 3,
      tolerance_pct: s.tolerancePct ?? s.tolerance_pct ?? wsStore.config.tolerance_pct,
      tolerance_days: s.toleranceDays ?? s.tolerance_days ?? wsStore.config.tolerance_days,
      use_seasonality: s.useSeasonality ?? s.use_seasonality ?? false,
      // Backend-computed seasonal envelope + chart-ready profile (no UI recompute):
      seasonal_low: s.seasonalLow ?? null,
      seasonal_high: s.seasonalHigh ?? null,
      monthly_profile: s.monthlyProfile ?? null,
      monthlyMuMap: s.monthlyMuMap || {},
      monthlyBehavior: s.monthlyBehavior || [],
      median_gap_days: s.medianGapDays ?? s.median_gap_days ?? 30,
      forecast_start_today: s.forecast_start_today ?? false,
      active: s.active !== false,
    }));
  },

  getForecast: async (sid) => {
    const res = await requestData("GET", `/pipelines/${pid()}/series/${sid}/forecast`, tparams());
    return { forecast: res?.forecast || [] };
  },

  getMlSummary: async () => {
    // Backend-computed ML analytics for the pipeline (chart-ready datasets).
    return requestData("GET", `/pipelines/${pid()}/ml-summary`, tparams());
  },

  getMonthlyBehavior: async (sid) => {
    const res = await requestData("GET", `/pipelines/${pid()}/series/${sid}/monthly-behavior`, tparams());
    return res?.monthlyBehavior || [];
  },

  updateSeriesConfig: async (sid, cfg) => {
    await requestData("PUT", `/pipelines/${pid()}/series/${sid}/config`, tparams(cfg));
    return { ok: true };
  },
};
