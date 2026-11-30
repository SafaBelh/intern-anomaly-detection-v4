package com.anomaly.detection.budget.dto;

import lombok.Data;
import java.util.ArrayList;
import java.util.List;

@Data
public class BudgetPreviewSettingsDTO {
    private Integer limit = 50;

    private List<String> sampleAxes = new ArrayList<>();
}
