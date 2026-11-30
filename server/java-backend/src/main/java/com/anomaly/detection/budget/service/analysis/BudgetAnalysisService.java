package com.anomaly.detection.budget.service.analysis;

import com.anomaly.detection.budget.dto.BudgetTemplateDTO;
import com.anomaly.detection.budget.service.core.BudgetConsumptionData;
import com.anomaly.detection.budget.service.preview.BudgetPreviewContext;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Service
public class BudgetAnalysisService {

    private final BudgetAnalysisCalculator analysisCalculator;
    private final BudgetGroupBreakdownService groupBreakdownService;

    public BudgetAnalysisService(BudgetAnalysisCalculator analysisCalculator,
                                 BudgetGroupBreakdownService groupBreakdownService) {
        this.analysisCalculator = analysisCalculator;
        this.groupBreakdownService = groupBreakdownService;
    }

    public Map<String, Object> analysis(BudgetTemplateDTO cfg, BudgetPreviewContext ctx,
            List<String> warnings, LocalDate today) {
        return analysisCalculator.analysis(cfg, ctx, warnings, today);
    }

    public List<Map<String, Object>> topGroupsFor(String key, Map<String, BudgetConsumptionData> consumption) {
        return groupBreakdownService.topGroupsFor(key, consumption);
    }
}
