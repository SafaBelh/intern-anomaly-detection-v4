package com.anomaly.detection.budget.service.simulation;

import com.anomaly.detection.budget.dto.BudgetDTO.MonthBudgetDTO;
import com.anomaly.detection.document.entity.Document;
import com.anomaly.detection.series.entity.Series;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@Service
public class BudgetSimulationBreakdownCalculator {

    private static final Logger log = LoggerFactory.getLogger(BudgetSimulationBreakdownCalculator.class);

    private static final String STATUS_UPCOMING = "UPCOMING";
    private static final String STATUS_IN_PROGRESS = "IN_PROGRESS";

    private static final String[] MONTH_NAMES = {
            "Janvier", "Février", "Mars", "Avril", "Mai", "Juin",
            "Juillet", "Août", "Septembre", "Octobre", "Novembre", "Décembre"
    };

    private final ObjectMapper objectMapper;

    public BudgetSimulationBreakdownCalculator(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    private static final class ExpectedPlan {
        double[] amounts;
        double scalingFactor;
    }

    private static final class YearProjection {
        List<MonthBudgetDTO> months = new ArrayList<>();
        double realYtd;
        double projectedYearEnd;
    }

    private static final class MonthBuildContext {
        double annualBudget;
        int year;
        int currentYear;
        int currentMonth;
        double tolerancePct;
        double[][] priorYearsSpendsMatrix;
    }

    BudgetSimulationBreakdown computeBudgetBreakdown(
            Series series,
            List<Document> activeDocuments,
            double annualBudget,
            int year,
            boolean isSimulation) {
        BudgetSimulationBreakdown bd = new BudgetSimulationBreakdown();
        bd.annualBudget = annualBudget;
        bd.realAmounts = realAmounts(activeDocuments, year);
        bd.unscaledAmounts = unscaledAmounts(series, monthlyMuMap(series));
        ExpectedPlan expected = expectedPlan(bd.unscaledAmounts, annualBudget);
        bd.expectedAmounts = expected.amounts;
        bd.scalingFactor = Math.round(expected.scalingFactor * 10000.0) / 10000.0;
        setConfidence(bd, activeDocuments, isSimulation);
        YearProjection projection = monthProjection(series, activeDocuments, bd, annualBudget, year);
        bd.months = projection.months;
        bd.realYtd = Math.round(projection.realYtd * 100.0) / 100.0;
        bd.projectedYearEnd = Math.round(projection.projectedYearEnd * 100.0) / 100.0;
        return bd;
    }

    private double[] realAmounts(List<Document> activeDocuments, int year) {
        double[] realAmounts = new double[13];
        for (int month = 1; month <= 12; month++) {
            final int m = month;
            double sumReal = activeDocuments.stream()
                    .filter(inv -> inv.getDate().getYear() == year && inv.getDate().getMonthValue() == m)
                    .mapToDouble(Document::getAmount)
                    .sum();
            realAmounts[month] = Math.round(sumReal * 100.0) / 100.0;
        }
        return realAmounts;
    }

    private Map<Integer, Double> monthlyMuMap(Series series) {
        Map<Integer, Double> monthlyMuMap = null;
        if (series.getMonthlyMu() != null) {
            try {
                monthlyMuMap = objectMapper.readValue(series.getMonthlyMu(), new TypeReference<Map<Integer, Double>>() {});
            } catch (Exception e) {
                log.warn("Failed to parse monthly mu: {}", e.getMessage());
            }
        }
        if (monthlyMuMap == null) monthlyMuMap = Collections.emptyMap();
        return monthlyMuMap;
    }

    private double[] unscaledAmounts(Series series, Map<Integer, Double> monthlyMuMap) {
        double[] unscaledAmounts = new double[13];
        for (int month = 1; month <= 12; month++) {
            if (Boolean.TRUE.equals(series.getUseSeasonality())) {
                unscaledAmounts[month] = monthlyMuMap.getOrDefault(month, 0.0);
            } else {
                unscaledAmounts[month] = series.getMu() != null ? series.getMu() : 0.0;
            }
        }
        return unscaledAmounts;
    }

    private ExpectedPlan expectedPlan(double[] unscaledAmounts, double annualBudget) {
        ExpectedPlan plan = new ExpectedPlan();
        plan.amounts = new double[13];
        double totalExpectedRaw = 0.0;
        for (int m = 1; m <= 12; m++) totalExpectedRaw += unscaledAmounts[m];

        if (totalExpectedRaw > 0) {
            plan.scalingFactor = annualBudget / totalExpectedRaw;
            for (int m = 1; m <= 12; m++) plan.amounts[m] = Math.round(unscaledAmounts[m] * plan.scalingFactor * 100.0) / 100.0;
        } else {
            plan.scalingFactor = 1.0;
            for (int m = 1; m <= 12; m++) plan.amounts[m] = Math.round((annualBudget / 12.0) * 100.0) / 100.0;
        }
        return plan;
    }

    private void setConfidence(BudgetSimulationBreakdown bd, List<Document> activeDocuments, boolean isSimulation) {
        activeDocuments.stream().map(Document::getDate).min(LocalDate::compareTo).ifPresentOrElse(minDate -> {
            long monthsHistory = ChronoUnit.MONTHS.between(minDate, LocalDate.now(ZoneId.systemDefault()));
            if (monthsHistory < 12) {
                bd.confidence = "LOW";
                bd.confidenceMessage = isSimulation
                        ? "Historique insuffisant (< 12 mois). Les prévisions saisonnières peuvent être peu fiables."
                        : "Historique insuffisant (< 12 mois). Les prévisions saisonnières et le budget implicite peuvent être peu fiables.";
            } else {
                bd.confidence = "HIGH";
                bd.confidenceMessage = "Historique suffisant. Les prévisions saisonnières sont basées sur le rythme réel passé.";
            }
        }, () -> {
            bd.confidence = "LOW";
            bd.confidenceMessage = "Aucun historique trouvé pour cette série. Confiance faible.";
        });
    }

    private YearProjection monthProjection(Series series, List<Document> activeDocuments,
            BudgetSimulationBreakdown bd, double annualBudget, int year) {
        LocalDate today = LocalDate.now(ZoneId.systemDefault());
        int currentYear = today.getYear();
        int currentMonth = today.getMonthValue();
        double tolerancePct = series.getTolerancePct() != null ? series.getTolerancePct() : 10.0;
        MonthBuildContext context = new MonthBuildContext();
        context.annualBudget = annualBudget;
        context.year = year;
        context.currentYear = currentYear;
        context.currentMonth = currentMonth;
        context.tolerancePct = tolerancePct;
        context.priorYearsSpendsMatrix = priorYearsSpendsMatrix(activeDocuments, year);

        YearProjection projection = new YearProjection();
        for (int month = 1; month <= 12; month++) {
            MonthBudgetDTO monthDto = monthDto(bd, context, month);
            projection.realYtd += realYtdContribution(monthDto);
            projection.projectedYearEnd += projectedContribution(monthDto, bd.expectedAmounts[month]);
            projection.months.add(monthDto);
        }
        return projection;
    }

    private double[][] priorYearsSpendsMatrix(List<Document> activeDocuments, int year) {
        double[][] matrix = new double[13][3];
        int[] validYears = {year - 3, year - 2, year - 1};
        int oldestYear = activeDocuments.stream().map(Document::getDate).min(LocalDate::compareTo)
                .map(LocalDate::getYear).orElse(year);
        for (int month = 1; month <= 12; month++) {
            final int m = month;
            for (int i = 0; i < 3; i++) {
                int y = validYears[i];
                double sumForYearMonth = 0.0;
                if (y >= oldestYear) {
                    final int finalY = y;
                    sumForYearMonth = activeDocuments.stream()
                            .filter(inv -> inv.getDate().getYear() == finalY && inv.getDate().getMonthValue() == m)
                            .mapToDouble(Document::getAmount)
                            .sum();
                }
                matrix[month][i] = Math.round(sumForYearMonth * 100.0) / 100.0;
            }
        }
        return matrix;
    }

    private MonthBudgetDTO monthDto(BudgetSimulationBreakdown bd, MonthBuildContext context, int month) {
        MonthBudgetDTO dto = baseMonthDto(bd, context.annualBudget, month, context.priorYearsSpendsMatrix);
        boolean isFuture = (context.year > context.currentYear) || (context.year == context.currentYear && month > context.currentMonth);
        boolean isCurrent = (context.year == context.currentYear && month == context.currentMonth);
        if (isFuture) applyFutureMonth(dto);
        else if (isCurrent) applyCurrentMonth(dto, bd.realAmounts[month]);
        else applyCompletedMonth(dto, bd.realAmounts[month], bd.expectedAmounts[month], context.tolerancePct);
        return dto;
    }

    private MonthBudgetDTO baseMonthDto(BudgetSimulationBreakdown bd, double annualBudget, int month,
            double[][] priorYearsSpendsMatrix) {
        MonthBudgetDTO dto = new MonthBudgetDTO();
        dto.setMonth(month);
        dto.setMonthName(MONTH_NAMES[month - 1]);
        dto.setExpectedAmount(bd.expectedAmounts[month]);
        dto.setNormalRhythmAmount(Math.round((annualBudget / 12.0) * 100.0) / 100.0);
        dto.setSeasonalityAvgAmount(bd.unscaledAmounts[month]);
        dto.setScalingFactor(bd.scalingFactor);
        dto.setPriorYearsSpends(List.of(priorYearsSpendsMatrix[month][0], priorYearsSpendsMatrix[month][1], priorYearsSpendsMatrix[month][2]));
        return dto;
    }

    private void applyFutureMonth(MonthBudgetDTO dto) {
        dto.setRealAmount(0.0);
        dto.setVariance(null);
        dto.setVariancePct(null);
        dto.setStatus(STATUS_UPCOMING);
    }

    private void applyCurrentMonth(MonthBudgetDTO dto, double realAmount) {
        dto.setRealAmount(realAmount);
        dto.setVariance(null);
        dto.setVariancePct(null);
        dto.setStatus(STATUS_IN_PROGRESS);
    }

    private void applyCompletedMonth(MonthBudgetDTO dto, double real, double expected, double tolerancePct) {
        double variance = real - expected;
        double varPct = expected > 0 ? (variance / expected) * 100.0 : 0.0;
        dto.setRealAmount(real);
        dto.setVariance(Math.round(variance * 100.0) / 100.0);
        dto.setVariancePct(Math.round(varPct * 100.0) / 100.0);
        dto.setStatus(monthStatus(variance, expected, tolerancePct));
    }

    private String monthStatus(double variance, double expected, double tolerancePct) {
        if (variance > (expected * tolerancePct / 100.0)) return "CRITICAL";
        if (variance < -(expected * tolerancePct / 100.0)) return "UNDER_CONSUMPTION";
        return "NORMAL";
    }

    private double realYtdContribution(MonthBudgetDTO dto) {
        return STATUS_UPCOMING.equals(dto.getStatus()) ? 0.0 : dto.getRealAmount();
    }

    private double projectedContribution(MonthBudgetDTO dto, double expectedAmount) {
        if (STATUS_UPCOMING.equals(dto.getStatus()) || STATUS_IN_PROGRESS.equals(dto.getStatus())) return expectedAmount;
        return dto.getRealAmount();
    }

    String computeOverrunMonth(BudgetSimulationBreakdown breakdown, int year) {
        LocalDate today = LocalDate.now(ZoneId.systemDefault());
        int currentYear = today.getYear();
        int currentMonth = today.getMonthValue();
        double runningCumulative = 0.0;
        for (int month = 1; month <= 12; month++) {
            boolean isCompletedOrCurrent = (year < currentYear) || (year == currentYear && month <= currentMonth);
            double spend = isCompletedOrCurrent ? breakdown.realAmounts[month] : breakdown.expectedAmounts[month];
            runningCumulative += spend;
            if (runningCumulative > breakdown.annualBudget && breakdown.annualBudget > 0) {
                return MONTH_NAMES[month - 1].toLowerCase();
            }
        }
        return null;
    }
}
