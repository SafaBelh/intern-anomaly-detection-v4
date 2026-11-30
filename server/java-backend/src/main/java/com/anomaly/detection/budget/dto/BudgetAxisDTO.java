package com.anomaly.detection.budget.dto;

import lombok.Data;

@Data
public class BudgetAxisDTO {

    private String key;

    private String label;

    private String budgetColumn;

    private String type;

    private java.util.Map<String, String> sourceColumns = new java.util.HashMap<>();

    private String nameTable;

    private String nameKeyColumn;

    private String nameColumn;
}
