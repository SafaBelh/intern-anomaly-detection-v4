const EMPTY_ALERTS = [];

export const selectAlertsForTenant = (state, tenantId) => {
  if (!tenantId) return EMPTY_ALERTS;
  return state.alerts.byTenantId[tenantId] || EMPTY_ALERTS;
};

export const selectUnreadAlertCountForTenant = (state, tenantId) => {
  return selectAlertsForTenant(state, tenantId).filter((alert) => !alert.read).length;
};
