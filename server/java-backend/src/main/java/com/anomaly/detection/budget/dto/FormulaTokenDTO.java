package com.anomaly.detection.budget.dto;

import lombok.Data;

@Data
public class FormulaTokenDTO {
    private String type;
    private String col;
    private String op;
    private String label;

    private Double value;
}
