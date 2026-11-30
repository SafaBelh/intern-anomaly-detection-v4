package com.anomaly.detection.budget.dto;

import java.util.List;
import java.util.UUID;

public record BudgetRecalculationResponse(
    UUID seriesId,
    String groupKey,
    String groupLabel,
    String rhythm,
    List<YearSpent> priorYears,
    Double calculatedAverage,
    Double realYtd,
    Double annualBudget,
    Double projectedYearEnd,
    Double remainingBudget,
    Double probableOverrun,
    String estimatedOverrunMonth,
    String status,
    Double normalRhythmMonthSpend,
    Double maxSeasonalityDeviation
) {
    public record YearSpent(Integer year, Double amount) {}
}
