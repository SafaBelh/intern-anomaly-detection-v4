package com.anomaly.detection.budget.repository;

import com.anomaly.detection.budget.entity.BudgetAllocation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BudgetAllocationRepository extends JpaRepository<BudgetAllocation, UUID> {
    List<BudgetAllocation> findAllByTenantIdAndConnectorIdAndExternalIdAndFiscalYear(
            UUID tenantId, UUID connectorId, String externalId, Integer fiscalYear);

    List<BudgetAllocation> findAllByTenantIdAndConnectorIdAndExternalId(
            UUID tenantId, UUID connectorId, String externalId);

    @Query("SELECT MAX(b.fiscalYear) FROM BudgetAllocation b WHERE b.tenantId = :tenantId "
            + "AND b.connectorId = :connectorId AND b.externalId = :externalId")
    Integer findMaxFiscalYearForLink(@Param("tenantId") UUID tenantId,
            @Param("connectorId") UUID connectorId, @Param("externalId") String externalId);

    Optional<BudgetAllocation> findByTenantIdAndConnectorIdAndExternalIdAndBudgetAxisKeyAndFiscalYear(
            UUID tenantId, UUID connectorId, String externalId, String budgetAxisKey, Integer fiscalYear);

    void deleteByTenantIdAndConnectorIdAndExternalIdAndFiscalYear(
            UUID tenantId, UUID connectorId, String externalId, Integer fiscalYear);

    void deleteAllByTenantIdAndConnectorIdAndExternalId(
            UUID tenantId, UUID connectorId, String externalId);
}
