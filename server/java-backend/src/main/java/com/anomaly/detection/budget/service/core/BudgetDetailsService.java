package com.anomaly.detection.budget.service.core;

import com.anomaly.detection.budget.dto.BudgetDTO;
import com.anomaly.detection.common.exception.SeriesNotFoundException;
import com.anomaly.detection.config.TenantContext;
import com.anomaly.detection.document.entity.Document;
import com.anomaly.detection.document.repository.DocumentRepository;
import com.anomaly.detection.series.entity.Series;
import com.anomaly.detection.series.repository.SeriesRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.Month;
import java.util.List;
import java.util.UUID;

@Service
public class BudgetDetailsService {

    private final SeriesRepository seriesRepository;
    private final DocumentRepository documentRepository;
    private final BudgetDetailsCalculator detailsCalculator;

    public BudgetDetailsService(SeriesRepository seriesRepository,
                                DocumentRepository documentRepository,
                                BudgetDetailsCalculator detailsCalculator) {
        this.seriesRepository = seriesRepository;
        this.documentRepository = documentRepository;
        this.detailsCalculator = detailsCalculator;
    }

    BudgetDTO getBudgetDetails(UUID seriesId, int year) {
        UUID tenantId = TenantContext.getTenantId();
        Series series = seriesRepository.findByIdAndTenantId(seriesId, tenantId)
                .orElseThrow(() -> new SeriesNotFoundException(seriesId.toString()));

        if (TenantContext.getExternalId() != null
                && (series.getExternalId() == null
                    || !series.getExternalId().equals(TenantContext.getExternalId())
                    || series.getConnectorId() == null
                    || !series.getConnectorId().equals(TenantContext.getConnectorId()))) {
            throw new SecurityException("Access denied: series mismatch for ERP connection");
        }

        List<Document> activeDocuments = documentRepository
                .findAllByTenantIdAndSeriesIdAndIgnoredFalseAndDateBetween(
                        tenantId, seriesId, LocalDate.of(1900, Month.JANUARY, 1), LocalDate.of(2099, Month.DECEMBER, 31)
                );

        if (TenantContext.getExternalId() != null) {
            activeDocuments = activeDocuments.stream()
                    .filter(inv -> inv.getExternalId() != null
                            && inv.getExternalId().equals(TenantContext.getExternalId()))
                    .toList();
        }

        double sumPriorYears = 0.0;
        int yearsWithData = 0;
        for (int y = year - 3; y <= year - 1; y++) {
            final int finalY = y;
            double yearSum = activeDocuments.stream()
                    .filter(inv -> inv.getDate().getYear() == finalY)
                    .mapToDouble(Document::getAmount)
                    .sum();
            if (yearSum > 0) {
                sumPriorYears += yearSum;
                yearsWithData++;
            }
        }
        double annualBudget = yearsWithData > 0 ? sumPriorYears / yearsWithData : 0.0;
        return detailsCalculator.calculate(seriesId, series, activeDocuments, annualBudget, year, false);
    }
}
