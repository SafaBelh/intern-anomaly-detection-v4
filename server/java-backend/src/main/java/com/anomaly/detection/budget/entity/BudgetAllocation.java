package com.anomaly.detection.budget.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "ai_budget_allocations", indexes = {
        @Index(name = "idx_budget_alloc_tenant", columnList = "tenant_id"),
        @Index(name = "idx_budget_alloc_connector", columnList = "connector_id"),
        @Index(name = "idx_budget_alloc_axis", columnList = "budget_axis_key"),
        @Index(name = "idx_budget_alloc_fiscal", columnList = "fiscal_year")
})

@Getter
@Setter
public class BudgetAllocation {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "connector_id", nullable = false)
    private UUID connectorId;

    @Column(name = "external_id", nullable = false)
    private String externalId;

    @Column(name = "budget_axis_key", nullable = false)
    private String budgetAxisKey;

    @Column(name = "fiscal_year", nullable = false)
    private Integer fiscalYear;

    @Column(name = "period_start", nullable = false)
    private LocalDate periodStart;

    @Column(name = "period_end", nullable = false)
    private LocalDate periodEnd;

    @Column(name = "allocated_amount", nullable = false)
    private Double allocatedAmount;

    @Column(name = "label")
    private String label;

    @Column(name = "currency")
    private String currency;

    @Column(name = "source_key")
    private String sourceKey;

    @Column(name = "extra_data", columnDefinition = "TEXT")
    private String extraData;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @PrePersist
    @PreUpdate
    void ensureDefaults() {
        updatedAt = Instant.now();
        if (budgetAxisKey == null || budgetAxisKey.isBlank()) budgetAxisKey = com.anomaly.detection.budget.service.shared.BudgetKeys.GLOBAL;
        if (allocatedAmount == null) allocatedAmount = 0.0;
    }
}
