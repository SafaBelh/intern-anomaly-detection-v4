package com.anomaly.detection.budget.dto;

import lombok.Data;

import java.time.LocalDate;
import java.util.UUID;

@Data
public class BudgetAllocationDTO {
    private UUID id;
    private UUID tenantId;
    private UUID connectorId;
    private String externalId;
    private String budgetAxisKey;
    private Integer fiscalYear;
    private LocalDate periodStart;
    private LocalDate periodEnd;
    private Double allocatedAmount;
    private String label;
    private String currency;
    private String sourceKey;
    private String extraData;
}
