package com.anomaly.detection.budget.service.allocation;

import com.anomaly.detection.budget.dto.BudgetAllocationDTO;
import com.anomaly.detection.budget.entity.BudgetAllocation;
import com.anomaly.detection.budget.service.shared.BudgetKeys;
import com.anomaly.detection.tenant.entity.TenantErpConnection;
import com.anomaly.detection.budget.repository.BudgetAllocationRepository;
import com.anomaly.detection.tenant.repository.TenantErpConnectionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.Month;
import java.util.List;
import java.util.UUID;

@Service
public class BudgetAllocationService {
    private final BudgetAllocationRepository allocationRepository;
    private final TenantErpConnectionRepository tenantErpConnectionRepository;

    public BudgetAllocationService(BudgetAllocationRepository allocationRepository,
                                   TenantErpConnectionRepository tenantErpConnectionRepository) {
        this.allocationRepository = allocationRepository;
        this.tenantErpConnectionRepository = tenantErpConnectionRepository;
    }

    @Transactional(readOnly = true)
    public List<BudgetAllocationDTO> list(UUID tenantId, UUID connectorId, Integer fiscalYear) {
        TenantErpConnection link = resolveLink(tenantId, connectorId);
        if (link == null) return List.of();
        List<BudgetAllocation> rows = fiscalYear != null
                ? allocationRepository.findAllByTenantIdAndConnectorIdAndExternalIdAndFiscalYear(
                        tenantId, link.getConnectorId(), link.getExternalId(), fiscalYear)
                : allocationRepository.findAllByTenantIdAndConnectorIdAndExternalId(
                        tenantId, link.getConnectorId(), link.getExternalId());
        return rows.stream().map(this::toDTO).toList();
    }

    @Transactional
    public List<BudgetAllocationDTO> replace(UUID tenantId, UUID connectorId, Integer fiscalYear,
                                             List<BudgetAllocationDTO> allocations) {
        TenantErpConnection link = resolveLink(tenantId, connectorId);
        if (link == null) throw new IllegalArgumentException("Aucune connexion ERP active pour ce tenant.");
        if (fiscalYear == null) throw new IllegalArgumentException("fiscalYear is required");
        allocationRepository.deleteByTenantIdAndConnectorIdAndExternalIdAndFiscalYear(
                tenantId, link.getConnectorId(), link.getExternalId(), fiscalYear);
        List<BudgetAllocation> saved = allocationRepository.saveAll((allocations != null ? allocations : List.<BudgetAllocationDTO>of()).stream()
                .map(dto -> toEntity(dto, tenantId, link, fiscalYear))
                .toList());
        return saved.stream().map(this::toDTO).toList();
    }

    private TenantErpConnection resolveLink(UUID tenantId, UUID connectorId) {
        List<TenantErpConnection> links = tenantErpConnectionRepository.findByTenantId(tenantId).stream()
                .filter(l -> Boolean.TRUE.equals(l.getActive()))
                .filter(l -> connectorId == null || connectorId.equals(l.getConnectorId()))
                .toList();
        return links.isEmpty() ? null : links.get(0);
    }

    private BudgetAllocation toEntity(BudgetAllocationDTO dto, UUID tenantId, TenantErpConnection link, Integer fiscalYear) {
        BudgetAllocation entity = new BudgetAllocation();
        entity.setTenantId(tenantId);
        entity.setConnectorId(link.getConnectorId());
        entity.setExternalId(link.getExternalId());
        entity.setBudgetAxisKey(dto.getBudgetAxisKey() != null && !dto.getBudgetAxisKey().isBlank()
                ? dto.getBudgetAxisKey().trim() : BudgetKeys.GLOBAL);
        entity.setFiscalYear(fiscalYear);
        entity.setPeriodStart(dto.getPeriodStart() != null ? dto.getPeriodStart() : LocalDate.of(fiscalYear, Month.JANUARY, 1));
        entity.setPeriodEnd(dto.getPeriodEnd() != null ? dto.getPeriodEnd() : LocalDate.of(fiscalYear, Month.DECEMBER, 31));
        entity.setAllocatedAmount(dto.getAllocatedAmount() != null ? dto.getAllocatedAmount() : 0.0);
        entity.setLabel(dto.getLabel());
        entity.setCurrency(dto.getCurrency());
        entity.setSourceKey(dto.getSourceKey());
        entity.setExtraData(dto.getExtraData());
        return entity;
    }

    private BudgetAllocationDTO toDTO(BudgetAllocation entity) {
        BudgetAllocationDTO dto = new BudgetAllocationDTO();
        dto.setId(entity.getId());
        dto.setTenantId(entity.getTenantId());
        dto.setConnectorId(entity.getConnectorId());
        dto.setExternalId(entity.getExternalId());
        dto.setBudgetAxisKey(entity.getBudgetAxisKey());
        dto.setFiscalYear(entity.getFiscalYear());
        dto.setPeriodStart(entity.getPeriodStart());
        dto.setPeriodEnd(entity.getPeriodEnd());
        dto.setAllocatedAmount(entity.getAllocatedAmount());
        dto.setLabel(entity.getLabel());
        dto.setCurrency(entity.getCurrency());
        dto.setSourceKey(entity.getSourceKey());
        dto.setExtraData(entity.getExtraData());
        return dto;
    }
}
