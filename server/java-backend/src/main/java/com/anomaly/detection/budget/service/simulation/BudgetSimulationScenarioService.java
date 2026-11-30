package com.anomaly.detection.budget.service.simulation;

import com.anomaly.detection.alert.dto.AlertDTO;
import com.anomaly.detection.budget.dto.BudgetDTO;
import com.anomaly.detection.budget.dto.BudgetSimulationDTO;
import com.anomaly.detection.config.TenantContext;
import com.anomaly.detection.document.entity.Document;
import com.anomaly.detection.series.entity.Series;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class BudgetSimulationScenarioService {

    private final BudgetSimulationDataService dataService;
    private final BudgetSimulationBreakdownCalculator breakdownCalculator;
    private final BudgetSimulationAlertCalculator alertCalculator;

    public BudgetSimulationScenarioService(BudgetSimulationDataService dataService,
                                           BudgetSimulationBreakdownCalculator breakdownCalculator,
                                           BudgetSimulationAlertCalculator alertCalculator) {
        this.dataService = dataService;
        this.breakdownCalculator = breakdownCalculator;
        this.alertCalculator = alertCalculator;
    }

    BudgetDTO simulateBudget(UUID seriesId, double annualBudget) {
        UUID tenantId = TenantContext.getTenantId();
        Series series = dataService.loadSeries(seriesId, tenantId);
        List<Document> activeDocuments = dataService.loadActiveDocuments(tenantId, seriesId);
        int year = LocalDate.now(ZoneId.systemDefault()).getYear();
        BudgetSimulationBreakdown bd = breakdownCalculator.computeBudgetBreakdown(series, activeDocuments, annualBudget, year, true);

        double remainingBudget = Math.max(0.0, bd.annualBudget - bd.realYtd);
        double probableOverrun = Math.max(0.0, bd.projectedYearEnd - bd.annualBudget);
        String overrunMonth = breakdownCalculator.computeOverrunMonth(bd, year);

        BudgetDTO dto = new BudgetDTO();
        dto.setSeriesId(seriesId);
        dto.setGroupKey(series.getGroupKey());
        dto.setGroupLabel(series.getGroupLabel());
        dto.setYear(year);
        dto.setBudgetType("SIMULATION");
        dto.setAnnualBudget(Math.round(bd.annualBudget * 100.0) / 100.0);
        dto.setRealYtd(bd.realYtd);
        dto.setRemainingBudget(Math.round(remainingBudget * 100.0) / 100.0);
        dto.setProjectedYearEnd(bd.projectedYearEnd);
        dto.setProbableOverrun(Math.round(probableOverrun * 100.0) / 100.0);
        dto.setEstimatedOverrunMonth(overrunMonth);
        dto.setConfidence(bd.confidence);
        dto.setConfidenceMessage(bd.confidenceMessage);
        dto.setMonths(bd.months);
        return dto;
    }

    BudgetSimulationDTO simulateSingleSeries(UUID seriesId, double annualBudget, int year) {
        UUID tenantId = TenantContext.getTenantId();
        Series series = dataService.loadSeries(seriesId, tenantId);
        List<Document> activeDocuments = dataService.loadActiveDocuments(tenantId, seriesId);
        double historicalAnnualAverage = dataService.computeHistoricalAnnualAverage(activeDocuments, year);
        double tolerancePct = series.getTolerancePct() != null ? series.getTolerancePct() : 10.0;

        BudgetSimulationBreakdown bd = breakdownCalculator.computeBudgetBreakdown(series, activeDocuments, annualBudget, year, true);
        LocalDate today = LocalDate.now(ZoneId.systemDefault());
        int currentYear = today.getYear();
        int currentMonth = today.getMonthValue();

        Map<Integer, BudgetSimulationDTO.MonthBudgetDTO> monthlyBreakdown = new LinkedHashMap<>();
        double simProjectedYearEnd = 0.0;

        for (int month = 1; month <= 12; month++) {
            BudgetSimulationDTO.MonthBudgetDTO mDto = new BudgetSimulationDTO.MonthBudgetDTO();
            mDto.setMonth(month);
            mDto.setExpectedAmount(BigDecimal.valueOf(bd.expectedAmounts[month]));
            mDto.setRealAmount(BigDecimal.valueOf(bd.realAmounts[month]));

            boolean isFuture = (year > currentYear) || (year == currentYear && month > currentMonth);
            boolean isCurrent = (year == currentYear && month == currentMonth);

            if (isFuture) {
                mDto.setVariance(null);
                mDto.setStatus("UPCOMING");
                simProjectedYearEnd += bd.unscaledAmounts[month];
            } else if (isCurrent) {
                mDto.setVariance(null);
                mDto.setStatus("IN_PROGRESS");
                simProjectedYearEnd += bd.unscaledAmounts[month];
            } else {
                double real = bd.realAmounts[month];
                double expected = bd.expectedAmounts[month];
                double variance = real - expected;
                mDto.setVariance(BigDecimal.valueOf(Math.round(variance * 100.0) / 100.0));
                if (variance > (expected * tolerancePct / 100.0)) {
                    mDto.setStatus("CRITICAL");
                } else if (variance < -(expected * tolerancePct / 100.0)) {
                    mDto.setStatus("UNDER_CONSUMPTION");
                } else {
                    mDto.setStatus("NORMAL");
                }
                simProjectedYearEnd += real;
            }
            monthlyBreakdown.put(month, mDto);
        }

        double probableOverrun = Math.max(0.0, simProjectedYearEnd - annualBudget);
        BudgetSimulationAlertCalculator.SimulationAlertRequest alertRequest = new BudgetSimulationAlertCalculator.SimulationAlertRequest();
        alertRequest.series = series;
        alertRequest.year = year;
        alertRequest.annualBudget = annualBudget;
        alertRequest.expectedAmounts = bd.expectedAmounts;
        alertRequest.realAmounts = bd.realAmounts;
        alertRequest.tolerancePct = tolerancePct;
        alertRequest.probableOverrun = probableOverrun;
        alertRequest.projectedYearEnd = simProjectedYearEnd;
        List<AlertDTO> triggeredAlerts = alertCalculator.computeSimulationAlerts(alertRequest);

        BudgetSimulationDTO dto = new BudgetSimulationDTO();
        dto.setSeriesId(seriesId);
        dto.setGroupKey(series.getGroupKey());
        dto.setGroupLabel(series.getGroupLabel());
        dto.setBudgetType("SIMULATION");
        dto.setAnnualBudget(BigDecimal.valueOf(Math.round(annualBudget * 100.0) / 100.0));
        dto.setHistoricalAnnualAverage(BigDecimal.valueOf(Math.round(historicalAnnualAverage * 100.0) / 100.0));
        dto.setUseSeasonality(Boolean.TRUE.equals(series.getUseSeasonality()));
        dto.setMonthlyBreakdown(monthlyBreakdown);
        dto.setTriggeredAlerts(triggeredAlerts);
        dto.setProjectedYearEnd(BigDecimal.valueOf(Math.round(simProjectedYearEnd * 100.0) / 100.0));
        dto.setProbableOverrun(BigDecimal.valueOf(Math.round(probableOverrun * 100.0) / 100.0));
        dto.setBudgetRespected(simProjectedYearEnd <= annualBudget);
        return dto;
    }

    List<BudgetSimulationDTO> simulateAllSeries(UUID pipelineId, double annualBudget, int year) {
        UUID tenantId = TenantContext.getTenantId();
        List<Series> activeSeries = dataService.loadActiveSeries(tenantId, pipelineId);
        if (activeSeries.isEmpty()) {
            return Collections.emptyList();
        }

        Map<UUID, Double> implicitBudgets = new LinkedHashMap<>();
        double totalImplicit = 0.0;

        for (Series s : activeSeries) {
            List<Document> documents = dataService.loadActiveDocuments(tenantId, s.getId());
            double histAvg = dataService.computeHistoricalAnnualAverage(documents, year);
            implicitBudgets.put(s.getId(), histAvg);
            totalImplicit += histAvg;
        }

        List<BudgetSimulationDTO> results = new ArrayList<>();
        for (Series s : activeSeries) {
            double allocated = totalImplicit > 0
                    ? (implicitBudgets.get(s.getId()) / totalImplicit) * annualBudget
                    : annualBudget / activeSeries.size();
            results.add(simulateSingleSeries(s.getId(), allocated, year));
        }
        return results;
    }
}
