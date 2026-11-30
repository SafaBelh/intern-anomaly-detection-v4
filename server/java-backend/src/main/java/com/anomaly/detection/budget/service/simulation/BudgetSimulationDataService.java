package com.anomaly.detection.budget.service.simulation;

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
public class BudgetSimulationDataService {

    private final SeriesRepository seriesRepository;
    private final DocumentRepository documentRepository;

    public BudgetSimulationDataService(SeriesRepository seriesRepository,
                                       DocumentRepository documentRepository) {
        this.seriesRepository = seriesRepository;
        this.documentRepository = documentRepository;
    }

    Series loadSeries(UUID seriesId, UUID tenantId) {
        Series series = seriesRepository.findByIdAndTenantId(seriesId, tenantId)
                .orElseThrow(() -> new SeriesNotFoundException(seriesId.toString()));
        if (TenantContext.getExternalId() != null
                && (series.getExternalId() == null
                    || !series.getExternalId().equals(TenantContext.getExternalId())
                    || series.getConnectorId() == null
                    || !series.getConnectorId().equals(TenantContext.getConnectorId()))) {
            throw new SecurityException("Access denied: series mismatch for ERP connection");
        }
        return series;
    }

    List<Document> loadActiveDocuments(UUID tenantId, UUID seriesId) {
        List<Document> activeDocuments = documentRepository
                .findAllByTenantIdAndSeriesIdAndIgnoredFalseAndDateBetween(
                        tenantId, seriesId, LocalDate.of(1900, Month.JANUARY, 1), LocalDate.of(2099, Month.DECEMBER, 31));
        if (TenantContext.getExternalId() != null) {
            activeDocuments = activeDocuments.stream()
                    .filter(inv -> inv.getExternalId() != null
                            && inv.getExternalId().equals(TenantContext.getExternalId()))
                    .toList();
        }
        return activeDocuments;
    }

    List<Series> loadActiveSeries(UUID tenantId, UUID pipelineId) {
        List<Series> activeSeries = seriesRepository.findAllByTenantIdAndPipelineIdAndActiveTrue(tenantId, pipelineId);
        if (TenantContext.getExternalId() != null) {
            activeSeries = activeSeries.stream()
                    .filter(s -> s.getExternalId() != null
                            && s.getExternalId().equals(TenantContext.getExternalId())
                            && s.getConnectorId() != null
                            && s.getConnectorId().equals(TenantContext.getConnectorId()))
                    .toList();
        }
        return activeSeries;
    }

    double computeHistoricalAnnualAverage(List<Document> documents, int year) {
        double sum = 0.0;
        int count = 0;
        for (int y = year - 3; y <= year - 1; y++) {
            final int finalY = y;
            double ys = documents.stream()
                    .filter(inv -> inv.getDate().getYear() == finalY)
                    .mapToDouble(Document::getAmount)
                    .sum();
            if (ys > 0) {
                sum += ys;
                count++;
            }
        }
        return count > 0 ? sum / count : 0.0;
    }
}
