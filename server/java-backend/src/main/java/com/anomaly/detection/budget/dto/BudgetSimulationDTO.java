package com.anomaly.detection.budget.dto;

import com.anomaly.detection.alert.dto.AlertDTO;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Getter
@Setter
public class BudgetSimulationDTO {
    private UUID seriesId;
    private String groupKey;
    private String groupLabel;
    private String budgetType = "SIMULATION";
    private BigDecimal annualBudget;
    private BigDecimal historicalAnnualAverage;
    private boolean useSeasonality;
    private Map<Integer, MonthBudgetDTO> monthlyBreakdown;
    private List<AlertDTO> triggeredAlerts;
    private BigDecimal projectedYearEnd;
    private BigDecimal probableOverrun;
    private boolean budgetRespected;

    @Getter
    @Setter
    public static class MonthBudgetDTO {
        private int month;
        private BigDecimal expectedAmount;
        private BigDecimal realAmount;
        private BigDecimal variance;
        private String status;
    }
}
