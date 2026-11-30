package com.anomaly.detection.budget.service.core;

import com.anomaly.detection.budget.dto.BudgetDTO;
import com.anomaly.detection.budget.dto.BudgetRecalculationResponse;
import com.anomaly.detection.budget.dto.BudgetSimulationDTO;
import com.anomaly.detection.budget.service.simulation.BudgetSimulationService;
import com.anomaly.detection.series.entity.Series;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class BudgetService {

    private final BudgetDetailsService detailsService;
    private final BudgetAlertService alertService;
    private final BudgetSimulationService budgetSimulationService;
    private final BudgetRecalculationService recalculationService;

    public BudgetService(BudgetDetailsService detailsService,
                         BudgetAlertService alertService,
                         BudgetSimulationService budgetSimulationService,
                         BudgetRecalculationService recalculationService) {
        this.detailsService = detailsService;
        this.alertService = alertService;
        this.budgetSimulationService = budgetSimulationService;
        this.recalculationService = recalculationService;
    }

    @Transactional(readOnly = true)
    public BudgetDTO getBudgetDetails(UUID seriesId, int year) {
        return detailsService.getBudgetDetails(seriesId, year);
    }

    @Transactional
    public void checkAndGenerateAlerts(UUID tenantId, Series series, int year) {
        alertService.checkAndGenerateAlerts(tenantId, series, year);
    }

    @Transactional
    public void checkAndGenerateAlertsForSeries(UUID seriesId, int year) {
        alertService.checkAndGenerateAlertsForSeries(seriesId, year);
    }

    @Transactional
    public int refreshAllBudgetsBatched(UUID pipelineId, int year) {
        return alertService.refreshAllBudgetsBatched(pipelineId, year);
    }

    @Transactional(readOnly = true)
    public BudgetDTO simulateBudget(UUID seriesId, double annualBudget) {
        return budgetSimulationService.simulateBudget(seriesId, annualBudget);
    }

    @Transactional(readOnly = true)
    public BudgetSimulationDTO simulateSingleSeries(UUID seriesId, double annualBudget, int year) {
        return budgetSimulationService.simulateSingleSeries(seriesId, annualBudget, year);
    }

    @Transactional(readOnly = true)
    public List<BudgetSimulationDTO> simulateAllSeries(UUID pipelineId, double annualBudget, int year) {
        return budgetSimulationService.simulateAllSeries(pipelineId, annualBudget, year);
    }

    @Transactional
    public List<BudgetRecalculationResponse> computeAndDisplayAllBudgets(UUID pipelineId, int year) {
        return recalculationService.computeAndDisplayAllBudgets(pipelineId, year);
    }
}
