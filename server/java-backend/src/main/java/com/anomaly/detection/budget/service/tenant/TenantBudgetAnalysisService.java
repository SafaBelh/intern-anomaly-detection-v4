package com.anomaly.detection.budget.service.tenant;

import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

@Service
public class TenantBudgetAnalysisService {

    private final TenantBudgetConsolidationService consolidationService;
    private final TenantBudgetOverviewService overviewService;

    public TenantBudgetAnalysisService(TenantBudgetConsolidationService consolidationService,
                                       TenantBudgetOverviewService overviewService) {
        this.consolidationService = consolidationService;
        this.overviewService = overviewService;
    }

    public Map<String, Object> budgetAnalysisForTenant(UUID tenantId, LocalDate targetDate, UUID connectorId) {
        return consolidationService.budgetAnalysisForTenant(tenantId, targetDate, connectorId);
    }

    public Map<String, Object> budgetConnectorsForTenant(UUID tenantId) {
        return overviewService.budgetConnectorsForTenant(tenantId);
    }
}
