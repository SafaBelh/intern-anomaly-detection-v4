package com.anomaly.detection.budget.dto;

import java.util.List;
import java.util.UUID;

public record AutomaticBudgetResponse(
    UUID seriesId,
    String groupKey,
    String rhythm,
    Integer currentYear,
    List<YearSpent> priorYears,
    Double averageAmount,
    Boolean hasPriorYears
) {
    public record YearSpent(Integer year, Double amount) {}
}
