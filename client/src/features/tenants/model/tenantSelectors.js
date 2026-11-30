import { createSelector } from "@reduxjs/toolkit";
import { resolveIdentityColor } from "@/utils/stableColors";

const EMPTY_OBJECT = {};
const EMPTY_ARRAY = [];

export const selectTenants = (state) => state.tenants.tenants || EMPTY_ARRAY;
const selectActiveTenantId = (state) => state.tenants.activeTenantId;
const selectActiveTenantName = (state) => state.tenants.activeTenantName;
export const selectActivePartnerId = (state) => state.tenants.activePartnerId;
export const selectTenantStatsById = (state) => state.tenants.tenantStatsById || EMPTY_OBJECT;

export function enrichTenantWithStats(tenant, stats) {
  if (!tenant) return tenant;
  const fallbackLogo = (tenant.name || "?")
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part.charAt(0).toUpperCase())
    .join("") || "?";
  const invoiceCount = Number(stats?.invoicesCount ?? stats?.documentsCount ?? stats?.totalInvoices ?? 0);
  const anomalyCount = Number(stats?.anomaliesCount ?? stats?.totalAnomalies ?? 0);

  return {
    ...tenant,
    plan: tenant.role || "USER",
    mrr: stats?.mrr ?? 0,
    invoiceCount,
    anomalyCount,
    anomalyRate: invoiceCount ? anomalyCount / invoiceCount : 0,
    color: resolveIdentityColor(tenant.color, tenant.id, tenant.name),
    logo: tenant.logo || fallbackLogo,
  };
}

// Memoized: returns a stable array reference while tenants/stats are unchanged,
// so consuming components don't re-render in a loop (React-Redux warning).
export const selectEnrichedTenants = createSelector(
  [selectTenants, selectTenantStatsById],
  (tenants, statsById) =>
    tenants.map((tenant) => enrichTenantWithStats(tenant, statsById[tenant.id] || EMPTY_OBJECT)),
);

export const selectActiveTenant = createSelector(
  [selectActiveTenantId, selectActiveTenantName, selectTenants, selectTenantStatsById],
  (activeTenantId, activeTenantName, tenants, statsById) => {
    if (!activeTenantId) return null;

    const tenant = tenants.find((item) => item.id === activeTenantId);
    return tenant
      ? enrichTenantWithStats(tenant, statsById[activeTenantId] || EMPTY_OBJECT)
      : { id: activeTenantId, name: activeTenantName || activeTenantId };
  },
);
