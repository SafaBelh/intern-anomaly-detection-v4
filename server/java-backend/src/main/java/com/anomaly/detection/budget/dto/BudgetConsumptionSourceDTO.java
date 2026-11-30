package com.anomaly.detection.budget.dto;
import com.anomaly.detection.pipeline.dto.config.Condition;
import com.anomaly.detection.pipeline.dto.config.JoinConfigDTO;

import lombok.Data;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Data
public class BudgetConsumptionSourceDTO {

    private String kind;
    private Boolean enabled = false;
    private String table;
    private String amountColumn;
    private String dateColumn;
    private String statusColumn;

    private String idColumn;

    private String tenantColumn;

    private List<String> finalStatuses = new ArrayList<>();

    private String sourceKeyColumn;

    private Map<String, String> axisMappings = new LinkedHashMap<>();
    private List<JoinConfigDTO> joins = new ArrayList<>();
    private List<Condition> filters = new ArrayList<>();
}
