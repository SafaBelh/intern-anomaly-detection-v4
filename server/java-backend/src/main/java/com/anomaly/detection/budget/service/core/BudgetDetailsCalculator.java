package com.anomaly.detection.budget.service.core;

import com.anomaly.detection.budget.dto.BudgetDTO;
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
import java.util.Optional;
import java.util.UUID;

@Service
public class BudgetDetailsCalculator {

    private static final Logger log = LoggerFactory.getLogger(BudgetDetailsCalculator.class);

    private static final String STATUS_UPCOMING = "UPCOMING";
    private static final String STATUS_IN_PROGRESS = "IN_PROGRESS";

    private static final String[] MONTH_NAMES = {
            "Janvier", "Février", "Mars", "Avril", "Mai", "Juin",
            "Juillet", "Août", "Septembre", "Octobre", "Novembre", "Décembre"
    };

    private final ObjectMapper objectMapper;

    public BudgetDetailsCalculator(ObjectMapper objectMapper) {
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
        double scalingFactor;
        double[][] priorYearsSpendsMatrix;
    }

    BudgetDTO calculate(UUID seriesId, Series series, List<Document> activeDocuments,
                        double annualBudget, int year, boolean isSimulation) {
        double[] realAmounts = realAmounts(activeDocuments, year);
        Map<Integer, Double> monthlyMuMap = monthlyMuMap(series);
        double[] unscaledAmounts = unscaledAmounts(series, monthlyMuMap);
        ExpectedPlan expected = expectedPlan(unscaledAmounts, annualBudget);

        String[] confidence = confidence(activeDocuments, isSimulation);
        YearProjection projection = monthProjection(series, activeDocuments, annualBudget, year, realAmounts, unscaledAmounts, expected);
        double realYtd = Math.round(projection.realYtd * 100.0) / 100.0;
        double projectedYearEnd = Math.round(projection.projectedYearEnd * 100.0) / 100.0;
        double remainingBudget = Math.max(0.0, annualBudget - realYtd);
        double probableOverrun = Math.max(0.0, projectedYearEnd - annualBudget);
        String overrunMonth = computeOverrunMonth(realAmounts, expected.amounts, annualBudget, year);

        BudgetDTO dto = new BudgetDTO();
        dto.setSeriesId(seriesId);
        dto.setGroupKey(series.getGroupKey());
        dto.setGroupLabel(series.getGroupLabel());
        dto.setYear(year);
        dto.setBudgetType("IMPLICIT");
        dto.setAnnualBudget(Math.round(annualBudget * 100.0) / 100.0);
        dto.setRealYtd(realYtd);
        dto.setRemainingBudget(Math.round(remainingBudget * 100.0) / 100.0);
        dto.setProjectedYearEnd(projectedYearEnd);
        dto.setProbableOverrun(Math.round(probableOverrun * 100.0) / 100.0);
        dto.setEstimatedOverrunMonth(overrunMonth);
        dto.setConfidence(confidence[0]);
        dto.setConfidenceMessage(confidence[1]);
        dto.setMonths(projection.months);
        return dto;
    }

    private ExpectedPlan expectedPlan(double[] unscaledAmounts, double annualBudget) {
        ExpectedPlan plan = new ExpectedPlan();
        plan.amounts = new double[13];
        double totalExpectedRaw = totalExpectedRaw(unscaledAmounts);
        if (totalExpectedRaw > 0) {
            plan.scalingFactor = annualBudget / totalExpectedRaw;
            for (int m = 1; m <= 12; m++) plan.amounts[m] = Math.round(unscaledAmounts[m] * plan.scalingFactor * 100.0) / 100.0;
        } else {
            plan.scalingFactor = 1.0;
            for (int m = 1; m <= 12; m++) plan.amounts[m] = Math.round((annualBudget / 12.0) * 100.0) / 100.0;
        }
        plan.scalingFactor = Math.round(plan.scalingFactor * 10000.0) / 10000.0;
        return plan;
    }

    private YearProjection monthProjection(Series series, List<Document> activeDocuments, double annualBudget, int year,
            double[] realAmounts, double[] unscaledAmounts, ExpectedPlan expected) {
        MonthBuildContext context = monthBuildContext(series, activeDocuments, annualBudget, year, expected.scalingFactor);
        YearProjection projection = new YearProjection();
        for (int month = 1; month <= 12; month++) {
            MonthBudgetDTO dto = monthDto(context, month, realAmounts[month], unscaledAmounts[month], expected.amounts[month]);
            projection.realYtd += realYtdContribution(dto);
            projection.projectedYearEnd += projectedContribution(dto, expected.amounts[month]);
            projection.months.add(dto);
        }
        return projection;
    }

    private MonthBuildContext monthBuildContext(Series series, List<Document> activeDocuments,
            double annualBudget, int year, double scalingFactor) {
        LocalDate today = LocalDate.now(ZoneId.systemDefault());
        MonthBuildContext context = new MonthBuildContext();
        context.annualBudget = annualBudget;
        context.year = year;
        context.currentYear = today.getYear();
        context.currentMonth = today.getMonthValue();
        context.tolerancePct = series.getTolerancePct() != null ? series.getTolerancePct() : 10.0;
        context.scalingFactor = scalingFactor;
        context.priorYearsSpendsMatrix = priorYearsSpendsMatrix(activeDocuments, year);
        return context;
    }

    private MonthBudgetDTO monthDto(MonthBuildContext context, int month, double real, double unscaled, double expected) {
        MonthBudgetDTO dto = baseMonthDto(context, month, unscaled, expected);
        boolean isFuture = (context.year > context.currentYear) || (context.year == context.currentYear && month > context.currentMonth);
        boolean isCurrent = (context.year == context.currentYear && month == context.currentMonth);
        if (isFuture) applyFutureMonth(dto);
        else if (isCurrent) applyCurrentMonth(dto, real);
        else applyCompletedMonth(dto, real, expected, context.tolerancePct);
        return dto;
    }

    private MonthBudgetDTO baseMonthDto(MonthBuildContext context, int month, double unscaled, double expected) {
        MonthBudgetDTO dto = new MonthBudgetDTO();
        dto.setMonth(month);
        dto.setMonthName(MONTH_NAMES[month - 1]);
        dto.setExpectedAmount(expected);
        dto.setNormalRhythmAmount(Math.round((context.annualBudget / 12.0) * 100.0) / 100.0);
        dto.setSeasonalityAvgAmount(unscaled);
        dto.setScalingFactor(context.scalingFactor);
        dto.setPriorYearsSpends(List.of(context.priorYearsSpendsMatrix[month][0],
                context.priorYearsSpendsMatrix[month][1], context.priorYearsSpendsMatrix[month][2]));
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
        return monthlyMuMap != null ? monthlyMuMap : Collections.emptyMap();
    }

    private double[] unscaledAmounts(Series series, Map<Integer, Double> monthlyMuMap) {
        double[] unscaledAmounts = new double[13];
        for (int month = 1; month <= 12; month++) {
            double rawExpected;
            if (Boolean.TRUE.equals(series.getUseSeasonality())) {
                rawExpected = monthlyMuMap.getOrDefault(month, 0.0);
            } else {
                rawExpected = series.getMu() != null ? series.getMu() : 0.0;
            }
            unscaledAmounts[month] = rawExpected;
        }
        return unscaledAmounts;
    }

    private double totalExpectedRaw(double[] unscaledAmounts) {
        double totalExpectedRaw = 0.0;
        for (int m = 1; m <= 12; m++) {
            totalExpectedRaw += unscaledAmounts[m];
        }
        return totalExpectedRaw;
    }

    private String[] confidence(List<Document> activeDocuments, boolean isSimulation) {
        Optional<LocalDate> minDateOpt = activeDocuments.stream()
                .map(Document::getDate)
                .min(LocalDate::compareTo);
        if (minDateOpt.isPresent()) {
            long monthsHistory = ChronoUnit.MONTHS.between(minDateOpt.get(), LocalDate.now(ZoneId.systemDefault()));
            if (monthsHistory < 12) {
                return new String[]{"LOW", isSimulation
                        ? "Historique insuffisant (< 12 mois). Les prévisions saisonnières peuvent être peu fiables."
                        : "Historique insuffisant (< 12 mois). Les prévisions saisonnières et le budget implicite peuvent être peu fiables."};
            }
            return new String[]{"HIGH", "Historique suffisant. Les prévisions saisonnières sont basées sur le rythme réel passé."};
        }
        return new String[]{"LOW", "Aucun historique trouvé pour cette série. Confiance faible."};
    }

    private double[][] priorYearsSpendsMatrix(List<Document> activeDocuments, int year) {
        double[][] priorYearsSpendsMatrix = new double[13][3];
        int[] validYears = {year - 3, year - 2, year - 1};
        Optional<LocalDate> minDate = activeDocuments.stream()
                .map(Document::getDate)
                .min(LocalDate::compareTo);
        int oldestYear = minDate.map(LocalDate::getYear).orElse(year);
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
                priorYearsSpendsMatrix[month][i] = Math.round(sumForYearMonth * 100.0) / 100.0;
            }
        }
        return priorYearsSpendsMatrix;
    }

    private String computeOverrunMonth(double[] realAmounts, double[] expectedAmounts, double annualBudget, int year) {
        LocalDate today = LocalDate.now(ZoneId.systemDefault());
        int currentYear = today.getYear();
        int currentMonth = today.getMonthValue();
        double runningCumulative = 0.0;
        for (int month = 1; month <= 12; month++) {
            boolean isCompletedOrCurrent = (year < currentYear) || (year == currentYear && month <= currentMonth);
            double spend = isCompletedOrCurrent ? realAmounts[month] : expectedAmounts[month];
            runningCumulative += spend;
            if (runningCumulative > annualBudget && annualBudget > 0) {
                return MONTH_NAMES[month - 1].toLowerCase();
            }
        }
        return null;
    }
}
