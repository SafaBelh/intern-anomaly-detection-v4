package com.anomaly.detection.budget.service.tenant;

import com.anomaly.detection.tenant.entity.TenantErpConnection;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class TenantBudgetOverviewService {

    private static final String KEY_BUDGET_CONNECTORS = "budgetConnectors";

    private final TenantBudgetScopeService scopeService;

    public TenantBudgetOverviewService(TenantBudgetScopeService scopeService) {
        this.scopeService = scopeService;
    }

    Map<String, Object> budgetConnectorsForTenant(UUID tenantId) {
        Map<String, Object> out = new LinkedHashMap<>();
        List<TenantErpConnection> connections = scopeService.budgetEnabledConnections(tenantId);
        out.put(KEY_BUDGET_CONNECTORS, scopeService.budgetConnectorsList(connections));
        return out;
    }
}
