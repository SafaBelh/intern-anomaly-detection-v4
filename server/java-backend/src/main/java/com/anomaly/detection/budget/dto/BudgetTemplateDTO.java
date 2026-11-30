package com.anomaly.detection.budget.dto;

import lombok.Data;
import java.util.ArrayList;
import java.util.List;

@Data
public class BudgetTemplateDTO {
    private Integer alertYellow = 75;
    private Integer alertRed = 90;

    private Boolean enabled = false;

    private String mode = "BY_AXES";

    private String envelopeType = "BUDGET";
    private BudgetSourceDTO budgetSource = new BudgetSourceDTO();
    private List<BudgetAxisDTO> axes = new ArrayList<>();
    private List<BudgetConsumptionSourceDTO> consumptionSources = new ArrayList<>();
    private BudgetFormulaDTO formula = new BudgetFormulaDTO();
    private BudgetForecastDTO forecast = new BudgetForecastDTO();
    private BudgetPreviewSettingsDTO previewSettings = new BudgetPreviewSettingsDTO();
}
