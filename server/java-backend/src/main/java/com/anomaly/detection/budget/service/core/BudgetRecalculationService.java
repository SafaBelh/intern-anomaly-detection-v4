package com.anomaly.detection.budget.service.core;

import com.anomaly.detection.budget.dto.BudgetDTO;
import com.anomaly.detection.budget.dto.BudgetDTO.MonthBudgetDTO;
import com.anomaly.detection.budget.dto.BudgetRecalculationResponse;
import com.anomaly.detection.config.TenantContext;
import com.anomaly.detection.document.entity.Document;
import com.anomaly.detection.document.repository.DocumentRepository;
import com.anomaly.detection.series.entity.Series;
import com.anomaly.detection.series.repository.SeriesRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.Month;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class BudgetRecalculationService {

    private static final Logger log = LoggerFactory.getLogger(BudgetRecalculationService.class);

    private final SeriesRepository seriesRepository;
    private final DocumentRepository documentRepository;
    private final BudgetAlertService alertService;
    private final BudgetDetailsService detailsService;

    public BudgetRecalculationService(SeriesRepository seriesRepository,
                                       DocumentRepository documentRepository,
                                       BudgetAlertService alertService,
                                       BudgetDetailsService detailsService) {
        this.seriesRepository = seriesRepository;
        this.documentRepository = documentRepository;
        this.alertService = alertService;
        this.detailsService = detailsService;
    }

    private static final class PriorYearStats {
        List<BudgetRecalculationResponse.YearSpent> years = new ArrayList<>();
        double sum;
        int yearsWithData;
    }

    List<BudgetRecalculationResponse> computeAndDisplayAllBudgets(UUID pipelineId, int year) {
        UUID tenantId = TenantContext.getTenantId();
        List<Series> activeSeries = seriesRepository.findAllByTenantIdAndPipelineIdAndActiveTrue(tenantId, pipelineId);
        List<BudgetRecalculationResponse> results = new ArrayList<>();

        for (Series series : activeSeries) {
            results.add(recalculateSeries(tenantId, series, year));
        }

        return results;
    }

    private BudgetRecalculationResponse recalculateSeries(UUID tenantId, Series series, int year) {
        List<Document> activeDocuments = documentRepository.findAllByTenantIdAndSeriesIdAndIgnoredFalseAndDateBetween(
                tenantId, series.getId(), LocalDate.of(1900, Month.JANUARY, 1), LocalDate.of(2099, Month.DECEMBER, 31));
        PriorYearStats priorStats = priorYearStats(activeDocuments, year);
        double average = averageBudget(series, priorStats);
        logBudgetComputation(series, year, priorStats, average);
        alertService.checkAndGenerateAlerts(tenantId, series, year);
        BudgetDTO details = detailsService.getBudgetDetails(series.getId(), year);
        double normalRhythmMonthSpend = Math.round((average / 12.0) * 100.0) / 100.0;
        return response(series, priorStats, average, details, normalRhythmMonthSpend);
    }

    private PriorYearStats priorYearStats(List<Document> activeDocuments, int year) {
        PriorYearStats stats = new PriorYearStats();
        for (int priorYear : List.of(year - 3, year - 2, year - 1)) {
            double annualSpend = annualSpend(activeDocuments, priorYear);
            stats.years.add(new BudgetRecalculationResponse.YearSpent(priorYear, annualSpend));
            if (annualSpend > 0) {
                stats.sum += annualSpend;
                stats.yearsWithData++;
            }
        }
        return stats;
    }

    private double annualSpend(List<Document> activeDocuments, int year) {
        double spend = activeDocuments.stream()
                .filter(inv -> inv.getDate().getYear() == year)
                .mapToDouble(Document::getAmount)
                .sum();
        return Math.round(spend * 100.0) / 100.0;
    }

    private double averageBudget(Series series, PriorYearStats priorStats) {
        double average = priorStats.yearsWithData > 0 ? priorStats.sum / priorStats.yearsWithData : fallbackAverage(series);
        return Math.round(average * 100.0) / 100.0;
    }

    private double fallbackAverage(Series series) {
        double fallbackDocument = series.getMu() != null ? series.getMu() : 0.0;
        return "Monthly".equalsIgnoreCase(calculateRhythm(series.getMedianGapDays())) ? fallbackDocument * 12.0 : fallbackDocument;
    }

    private void logBudgetComputation(Series series, int year, PriorYearStats priorStats, double average) {
        log.info(">>> [BUDGET COMPUTATION] Series: {} - {}", series.getGroupKey(), (series.getGroupLabel() != null ? series.getGroupLabel() : ""));
        for (BudgetRecalculationResponse.YearSpent ys : priorStats.years) {
            log.info("    Year {}: {} €", ys.year(), ys.amount());
        }
        log.info("    Calculated Average Budget (display only) for {}: {} €", year, average);
    }

    private BudgetRecalculationResponse response(Series series, PriorYearStats priorStats,
            double average, BudgetDTO details, double normalRhythmMonthSpend) {
        return new BudgetRecalculationResponse(
                series.getId(),
                series.getGroupKey(),
                series.getGroupLabel(),
                calculateRhythm(series.getMedianGapDays()),
                priorStats.years,
                average,
                details.getRealYtd(),
                details.getAnnualBudget(),
                details.getProjectedYearEnd(),
                details.getRemainingBudget(),
                details.getProbableOverrun(),
                details.getEstimatedOverrunMonth(),
                currentStatus(details),
                normalRhythmMonthSpend,
                maxSeasonalityDeviation(details, normalRhythmMonthSpend));
    }

    private String currentStatus(BudgetDTO details) {
        int currentMonth = LocalDate.now(ZoneId.systemDefault()).getMonthValue();
        return details.getMonths().stream()
                .filter(m -> m.getMonth() == currentMonth)
                .map(MonthBudgetDTO::getStatus)
                .findFirst()
                .orElse("NORMAL");
    }

    private double maxSeasonalityDeviation(BudgetDTO details, double normalRhythmMonthSpend) {
        double maxSeasonalityDeviation = 0.0;
        for (MonthBudgetDTO m : details.getMonths()) {
            double diff = Math.abs(m.getExpectedAmount() - normalRhythmMonthSpend);
            if (diff > maxSeasonalityDeviation) maxSeasonalityDeviation = diff;
        }
        return Math.round(maxSeasonalityDeviation * 100.0) / 100.0;
    }

    private String calculateRhythm(Integer days) {
        if (days == null || days <= 0) return "Unknown";
        if (days >= 360) return "Yearly";
        if (days >= 170 && days <= 190) return "Semi-Annually";
        if (days >= 80 && days <= 100) return "Quarterly";
        if (days >= 25 && days <= 35) return "Monthly";
        if (days >= 12 && days <= 16) return "Bi-Weekly";
        if (days >= 6 && days <= 8) return "Weekly";
        if (days == 1) return "Daily";
        return "Custom (" + days + " days)";
    }
}
