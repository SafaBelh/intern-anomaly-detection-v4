package com.anomaly.detection.budget.dto;

import lombok.Data;

@Data
public class BudgetForecastDTO {

    private String defaultTargetDateMode = "END_OF_YEAR";

    private String seasonalityMode = "SERIES";

    private java.util.List<Integer> ignoredYears = new java.util.ArrayList<>();
    private java.util.Map<String, String> ignoredYearNotes = new java.util.LinkedHashMap<>();

    private Integer analysisTolerancePct = 25;
}
