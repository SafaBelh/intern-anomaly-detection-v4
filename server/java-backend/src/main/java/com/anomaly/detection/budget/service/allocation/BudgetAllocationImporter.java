package com.anomaly.detection.budget.service.allocation;

import com.anomaly.detection.budget.entity.BudgetAllocation;
import com.anomaly.detection.budget.dto.BudgetSourceDTO;
import com.anomaly.detection.budget.dto.BudgetTemplateDTO;
import com.anomaly.detection.budget.repository.BudgetAllocationRepository;
import com.anomaly.detection.config.TenantContext;
import com.anomaly.detection.connector.entity.ErpConnector;
import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import com.anomaly.detection.tenant.entity.TenantErpConnection;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class BudgetAllocationImporter {

    private static final Logger log = LoggerFactory.getLogger(BudgetAllocationImporter.class);

    static final String AMOUNT_ALIAS = "amount";
    static final String DATE_ALIAS = "document_date";
    static final String YEAR_ALIAS = "budget_year";
    static final String START_ALIAS = "budget_period_start";
    static final String END_ALIAS = "budget_period_end";
    static final String CURRENCY_ALIAS = "budget_currency";
    static final String LABEL_ALIAS = "budget_label";
    static final String TENANT_ALIAS = "budget_tenant";
    private static final String AXIS_ALIAS_PREFIX = "budget_axis_";

    private final BudgetAllocationRepository allocationRepository;
    private final BudgetAllocationFetchService fetchService;
    private final BudgetAllocationRowMapper rowMapper;

    public BudgetAllocationImporter(BudgetAllocationRepository allocationRepository,
                                    BudgetAllocationFetchService fetchService,
                                    BudgetAllocationRowMapper rowMapper) {
        this.allocationRepository = allocationRepository;
        this.fetchService = fetchService;
        this.rowMapper = rowMapper;
    }

    @Transactional
    public int refresh(ErpConnector erp, TenantErpConnection link, BudgetTemplateDTO template) {
        if (!canImport(erp, link, template)) return 0;
        BudgetSourceDTO source = template.getBudgetSource();
        PipelineConfigDTO config = fetchService.buildFetchConfig(erp, source, template.getAxes());
        Map<String, BudgetAllocation> collapsed = collapseRows(fetchRows(erp, link, config), link, source, template);
        List<BudgetAllocation> allocations = upsertAllocations(collapsed);
        allocationRepository.saveAll(allocations);
        log.info("Imported {} budget allocation rows for tenant {} connector {}", allocations.size(),
                link.getTenantId(), link.getConnectorId());
        return allocations.size();
    }

    private boolean canImport(ErpConnector erp, TenantErpConnection link, BudgetTemplateDTO template) {
        if (erp == null || link == null || template == null || !Boolean.TRUE.equals(template.getEnabled())) return false;
        BudgetSourceDTO source = template.getBudgetSource();
        return source != null
                && !isBlank(source.getAllocatedAmountColumn())
                && (!isBlank(source.getAdapterSql()) || !isBlank(source.getTable()));
    }

    private List<Map<String, String>> fetchRows(ErpConnector erp, TenantErpConnection link, PipelineConfigDTO config) {
        TenantContext.TenantScope tenantScope = TenantContext.withTenant(link.getTenantId());
        try (tenantScope) {
            TenantContext.setConnectorId(link.getConnectorId());
            TenantContext.setExternalId(link.getExternalId());
            return fetchService.fetchRows(erp, link, config);
        }
    }

    private Map<String, BudgetAllocation> collapseRows(List<Map<String, String>> rows, TenantErpConnection link,
            BudgetSourceDTO source, BudgetTemplateDTO template) {
        Map<String, BudgetAllocation> collapsed = new LinkedHashMap<>();
        for (Map<String, String> raw : rows) {
            BudgetAllocation imported = rowMapper.toAllocation(raw, link, source, template.getAxes());
            if (imported != null) mergeAllocation(collapsed, imported);
        }
        return collapsed;
    }

    private void mergeAllocation(Map<String, BudgetAllocation> collapsed, BudgetAllocation imported) {
        String key = imported.getBudgetAxisKey() + "|" + imported.getFiscalYear();
        BudgetAllocation current = collapsed.get(key);
        if (current == null) {
            collapsed.put(key, imported);
        } else {
            current.setAllocatedAmount(amountOrZero(current.getAllocatedAmount()) + amountOrZero(imported.getAllocatedAmount()));
        }
    }

    private List<BudgetAllocation> upsertAllocations(Map<String, BudgetAllocation> collapsed) {
        List<BudgetAllocation> allocations = new ArrayList<>();
        for (BudgetAllocation imported : collapsed.values()) {
            BudgetAllocation target = allocationRepository
                    .findByTenantIdAndConnectorIdAndExternalIdAndBudgetAxisKeyAndFiscalYear(
                            imported.getTenantId(), imported.getConnectorId(), imported.getExternalId(),
                            imported.getBudgetAxisKey(), imported.getFiscalYear())
                    .orElseGet(BudgetAllocation::new);
            rowMapper.copy(imported, target);
            allocations.add(target);
        }
        return allocations;
    }

    private double amountOrZero(Double amount) {
        return amount != null ? amount : 0.0;
    }

    static String axisAlias(int index) {
        return AXIS_ALIAS_PREFIX + index;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
