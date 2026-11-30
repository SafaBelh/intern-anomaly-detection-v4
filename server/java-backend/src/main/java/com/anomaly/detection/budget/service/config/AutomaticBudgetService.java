package com.anomaly.detection.budget.service.config;

import com.anomaly.detection.config.TenantContext;
import com.anomaly.detection.budget.dto.AutomaticBudgetResponse;
import com.anomaly.detection.document.entity.Document;
import com.anomaly.detection.series.entity.Series;
import com.anomaly.detection.common.exception.SeriesNotFoundException;
import com.anomaly.detection.series.repository.SeriesRepository;
import com.anomaly.detection.document.repository.DocumentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.Month;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class AutomaticBudgetService {

    private final SeriesRepository seriesRepository;
    private final DocumentRepository documentRepository;

    public AutomaticBudgetService(SeriesRepository seriesRepository, DocumentRepository documentRepository) {
        this.seriesRepository = seriesRepository;
        this.documentRepository = documentRepository;
    }

    @Transactional(readOnly = true)
    public AutomaticBudgetResponse getAutomaticBudgetCalculation(UUID seriesId) {
        UUID tenantId = TenantContext.getTenantId();
        Series series = seriesRepository.findByIdAndTenantId(seriesId, tenantId)
                .orElseThrow(() -> new SeriesNotFoundException(seriesId.toString()));

        List<Document> activeDocuments = documentRepository
                .findAllByTenantIdAndSeriesIdAndIgnoredFalseAndDateBetween(
                        tenantId, seriesId, LocalDate.of(1900, Month.JANUARY, 1), LocalDate.of(2099, Month.DECEMBER, 31)
                );

        if (activeDocuments.isEmpty()) {
            int currentYear = LocalDate.now(ZoneId.systemDefault()).getYear();
            return new AutomaticBudgetResponse(
                    seriesId,
                    series.getGroupKey(),
                    calculateRhythm(series.getMedianGapDays()),
                    currentYear,
                    Collections.emptyList(),
                    0.0,
                    false
            );
        }

        int currentYear = activeDocuments.stream()
                .map(Document::getDate)
                .mapToInt(LocalDate::getYear)
                .max()
                .orElse(LocalDate.now(ZoneId.systemDefault()).getYear());

        Map<Integer, Double> priorYearsMap = activeDocuments.stream()
                .filter(inv -> inv.getDate().getYear() < currentYear)
                .collect(Collectors.groupingBy(
                        inv -> inv.getDate().getYear(),
                        Collectors.summingDouble(Document::getAmount)
                ));

        List<AutomaticBudgetResponse.YearSpent> priorYears = priorYearsMap.entrySet().stream()
                .map(entry -> new AutomaticBudgetResponse.YearSpent(
                        entry.getKey(),
                        Math.round(entry.getValue() * 100.0) / 100.0
                ))
                .sorted(Comparator.comparing(AutomaticBudgetResponse.YearSpent::year))
                .toList();

        double averageAmount;
        boolean hasPriorYears = !priorYears.isEmpty();
        if (hasPriorYears) {
            averageAmount = priorYears.stream()
                    .mapToDouble(AutomaticBudgetResponse.YearSpent::amount)
                    .average()
                    .orElse(0.0);
            averageAmount = Math.round(averageAmount * 100.0) / 100.0;
        } else {
            double mu = series.getMu() != null ? series.getMu() : 0.0;
            int gapDays = (series.getMedianGapDays() != null && series.getMedianGapDays() > 0)
                    ? series.getMedianGapDays() : 30;
            double occurrencesPerYear = 365.0 / gapDays;
            averageAmount = Math.round((mu * occurrencesPerYear) * 100.0) / 100.0;
        }

        return new AutomaticBudgetResponse(
                seriesId,
                series.getGroupKey(),
                calculateRhythm(series.getMedianGapDays()),
                currentYear,
                priorYears,
                averageAmount,
                hasPriorYears
        );
    }

    @Transactional(readOnly = true)
    public AutomaticBudgetResponse applyAutomaticBudget(UUID seriesId) {
        return getAutomaticBudgetCalculation(seriesId);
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
