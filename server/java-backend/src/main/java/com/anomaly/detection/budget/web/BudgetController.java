package com.anomaly.detection.budget.web;

import com.anomaly.detection.budget.dto.BudgetDTO;
import java.time.ZoneId;
import com.anomaly.detection.budget.dto.BudgetSimulationDTO;
import com.anomaly.detection.budget.dto.AutomaticBudgetResponse;
import com.anomaly.detection.budget.dto.BudgetRecalculationResponse;
import com.anomaly.detection.budget.service.config.AutomaticBudgetService;
import com.anomaly.detection.budget.service.simulation.BudgetSimulationService;
import com.anomaly.detection.budget.service.core.BudgetService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;

@RestController
@RequestMapping("/pipelines/{pipelineId}")
public class BudgetController {

    private static final String STATUS_SUCCESS_VALUE = "SUCCESS";
    private static final String KEY_MESSAGE = "message";
    private static final String KEY_STATUS = "status";

    private final BudgetService budgetService;
    private final AutomaticBudgetService automaticBudgetService;
    private final BudgetSimulationService budgetSimulationService;
    private final MessageSource messageSource;

    public BudgetController(BudgetService budgetService,
                            AutomaticBudgetService automaticBudgetService,
                            BudgetSimulationService budgetSimulationService,
                            MessageSource messageSource) {
        this.budgetService = budgetService;
        this.automaticBudgetService = automaticBudgetService;
        this.budgetSimulationService = budgetSimulationService;
        this.messageSource = messageSource;
    }

    @GetMapping("/series/{seriesId}/budget")
    public ResponseEntity<BudgetDTO> getBudget(
            @PathVariable UUID seriesId,
            @RequestParam(required = false) Integer year) {
        int targetYear = (year != null) ? year : java.time.LocalDate.now(ZoneId.systemDefault()).getYear();
        return ResponseEntity.ok(budgetService.getBudgetDetails(seriesId, targetYear));
    }

    @DeleteMapping("/series/{seriesId}/budget")
    public ResponseEntity<Map<String, Object>> deleteCustomBudget(
            @PathVariable UUID seriesId,
            @RequestParam Integer year) {
        return ResponseEntity.ok(Map.of(KEY_STATUS, STATUS_SUCCESS_VALUE, KEY_MESSAGE, "No-op: budgets are never persisted"));
    }

    @PostMapping("/series/{seriesId}/budget/refresh")
    public ResponseEntity<Map<String, Object>> refreshSeriesBudget(
            @PathVariable UUID seriesId,
            @RequestParam(required = false) Integer year) {
        int targetYear = (year != null) ? year : java.time.LocalDate.now(ZoneId.systemDefault()).getYear();
        budgetService.checkAndGenerateAlertsForSeries(seriesId, targetYear);
        String msg = messageSource.getMessage("budget.refresh.success", null, "Budget alerts scanned and refreshed", LocaleContextHolder.getLocale());
        return ResponseEntity.ok(Map.of(KEY_STATUS, STATUS_SUCCESS_VALUE, KEY_MESSAGE, msg));
    }

    @PostMapping("/budget/refresh")
    public ResponseEntity<Map<String, Object>> refreshAllBudgets(
            @PathVariable UUID pipelineId,
            @RequestParam(required = false) Integer year) {
        int targetYear = (year != null) ? year : java.time.LocalDate.now(ZoneId.systemDefault()).getYear();
        int processed = budgetService.refreshAllBudgetsBatched(pipelineId, targetYear);

        String msg = messageSource.getMessage("budget.refresh.all.success", new Object[]{processed},
                "Budget alerts scanned and refreshed for " + processed + " active series", LocaleContextHolder.getLocale());

        return ResponseEntity.ok(Map.of(
                KEY_STATUS, STATUS_SUCCESS_VALUE,
                KEY_MESSAGE, msg
        ));
    }

    @GetMapping("/series/{seriesId}/budget/automatic")
    public ResponseEntity<AutomaticBudgetResponse> getAutomaticBudget(
            @PathVariable UUID pipelineId,
            @PathVariable UUID seriesId) {
        return ResponseEntity.ok(automaticBudgetService.getAutomaticBudgetCalculation(seriesId));
    }

    @PostMapping("/series/{seriesId}/budget/automatic/apply")
    public ResponseEntity<AutomaticBudgetResponse> applyAutomaticBudget(
            @PathVariable UUID pipelineId,
            @PathVariable UUID seriesId) {
        return ResponseEntity.ok(automaticBudgetService.applyAutomaticBudget(seriesId));
    }

    @PostMapping("/series/{seriesId}/budget/simulate")
    public ResponseEntity<BudgetSimulationDTO> simulateSingleSeries(
            @PathVariable UUID pipelineId,
            @PathVariable UUID seriesId,
            @RequestParam Double annualBudget,
            @RequestParam int year) {
        return ResponseEntity.ok(budgetSimulationService.simulateSingleSeries(seriesId, annualBudget, year));
    }

    @PostMapping("/budget/simulate")
    public ResponseEntity<List<BudgetSimulationDTO>> simulateAllSeries(
            @PathVariable UUID pipelineId,
            @RequestParam Double annualBudget,
            @RequestParam int year) {
        return ResponseEntity.ok(budgetSimulationService.simulateAllSeries(pipelineId, annualBudget, year));
    }

    @PostMapping("/budget/recalculate-all")
    public ResponseEntity<List<BudgetRecalculationResponse>> recalculateAllBudgets(
            @PathVariable UUID pipelineId,
            @RequestParam(required = false) Integer year) {
        int targetYear = (year != null) ? year : java.time.LocalDate.now(ZoneId.systemDefault()).getYear();
        return ResponseEntity.ok(budgetService.computeAndDisplayAllBudgets(pipelineId, targetYear));
    }

}
