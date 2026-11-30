package com.anomaly.detection.budget.dto;

import lombok.Data;
import java.util.ArrayList;
import java.util.List;

@Data
public class BudgetFormulaDTO {

    private String mode = "DEFAULT";

    private List<FormulaTokenDTO> tokens = new ArrayList<>();
    private Boolean includeOrders = false;
    private Boolean includeFactures = true;
}
