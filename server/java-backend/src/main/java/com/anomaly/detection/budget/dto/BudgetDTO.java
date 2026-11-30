package com.anomaly.detection.budget.dto;

import lombok.Getter;
import lombok.Setter;

import java.util.List;
import java.util.UUID;

@Getter
@Setter
public class BudgetDTO {
    private UUID seriesId;
    private String groupKey;
    private String groupLabel;
    private Integer year;
    private String budgetType;
    private Double annualBudget;
    private Double realYtd;
    private Double factureEnCours;
    private Double remainingBudget;
    private Double projectedYearEnd;
    private Double probableOverrun;
    private String estimatedOverrunMonth;
    private String confidence;
    private String confidenceMessage;
    private List<MonthBudgetDTO> months;

    @Getter
    @Setter
    public static class MonthBudgetDTO {
        private Integer month;
        private String monthName;
        private Double realAmount;
        private Double expectedAmount;
        private Double variance;
        private Double variancePct;
        private String status;
        private Double normalRhythmAmount;
        private Double seasonalityAvgAmount;
        private Double scalingFactor;
        private List<Double> priorYearsSpends;
    }
}
