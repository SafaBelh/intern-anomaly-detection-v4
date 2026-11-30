package com.anomaly.detection.budget.service.simulation;

import com.anomaly.detection.budget.dto.BudgetDTO;
import com.anomaly.detection.budget.dto.BudgetSimulationDTO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class BudgetSimulationService {

    private final BudgetSimulationScenarioService scenarioService;

    public BudgetSimulationService(BudgetSimulationScenarioService scenarioService) {
        this.scenarioService = scenarioService;
    }

    @Transactional(readOnly = true)
    public BudgetDTO simulateBudget(UUID seriesId, double annualBudget) {
        return scenarioService.simulateBudget(seriesId, annualBudget);
    }

    @Transactional(readOnly = true)
    public BudgetSimulationDTO simulateSingleSeries(UUID seriesId, double annualBudget, int year) {
        return scenarioService.simulateSingleSeries(seriesId, annualBudget, year);
    }

    @Transactional(readOnly = true)
    public List<BudgetSimulationDTO> simulateAllSeries(UUID pipelineId, double annualBudget, int year) {
        return scenarioService.simulateAllSeries(pipelineId, annualBudget, year);
    }
}
