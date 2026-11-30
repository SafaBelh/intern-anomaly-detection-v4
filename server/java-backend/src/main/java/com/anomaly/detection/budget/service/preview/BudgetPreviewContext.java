package com.anomaly.detection.budget.service.preview;

import com.anomaly.detection.budget.dto.BudgetAxisDTO;
import com.anomaly.detection.budget.dto.BudgetConsumptionSourceDTO;
import com.anomaly.detection.budget.service.core.BudgetConsumptionData;
import com.anomaly.detection.series.entity.Series;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Getter
@Setter
public class BudgetPreviewContext {
    private LocalDate periodStart;
    private LocalDate periodEnd;
    private LocalDate target;
    private LocalDate consumedUntil;
    private int fiscalYear;
    private boolean erpFiscal;
    private boolean byAxes;
    private List<BudgetAxisDTO> axes;
    private List<BudgetConsumptionSourceDTO> sources;
    private Set<Integer> ignoredYears;
    private Map<String, Map<String, Object>> budgetRows;
    private Map<String, BudgetConsumptionData> consumption;
    private Set<String> allKeys;
    private List<Series> connectorSeries;
}
