package com.anomaly.detection.budget.service.simulation;

import com.anomaly.detection.budget.dto.BudgetDTO.MonthBudgetDTO;

import java.util.List;

class BudgetSimulationBreakdown {
    double[] expectedAmounts;
    double[] realAmounts;
    double[] unscaledAmounts;
    double scalingFactor;
    double realYtd;
    double projectedYearEnd;
    List<MonthBudgetDTO> months;
    double annualBudget;
    String confidence;
    String confidenceMessage;
}
