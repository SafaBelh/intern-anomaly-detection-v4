package com.anomaly.detection.series.service;

import com.anomaly.detection.config.TenantContext;
import java.time.ZoneId;
import com.anomaly.detection.document.entity.Document;
import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.series.entity.Series;
import com.anomaly.detection.pipeline.enums.PipelineKind;
import com.anomaly.detection.document.enums.RecordType;
import com.anomaly.detection.common.exception.PipelineNotFoundException;
import com.anomaly.detection.common.exception.SeriesNotFoundException;
import com.anomaly.detection.series.repository.SeriesRepository;
import com.anomaly.detection.document.repository.DocumentRepository;
import com.anomaly.detection.pipeline.repository.PipelineRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Service
public class SeriesMonthlyBehaviorService {

    private final SeriesRepository seriesRepository;
    private final PipelineRepository pipelineRepository;
    private final DocumentRepository documentRepository;

    public SeriesMonthlyBehaviorService(SeriesRepository seriesRepository,
                                        PipelineRepository pipelineRepository,
                                        DocumentRepository documentRepository) {
        this.seriesRepository = seriesRepository;
        this.pipelineRepository = pipelineRepository;
        this.documentRepository = documentRepository;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> compute(UUID pipelineId, UUID seriesId) {
        UUID tenantId = TenantContext.getTenantId();
        Series series = seriesRepository.findByIdAndTenantId(seriesId, tenantId)
                .orElseThrow(() -> new SeriesNotFoundException(seriesId.toString()));
        Pipeline pipeline = pipelineRepository.findByIdAndTenantId(pipelineId, tenantId)
                .orElseThrow(() -> new PipelineNotFoundException(pipelineId.toString()));
        if (pipeline.getKind() != PipelineKind.COMMANDE) {
            throw new IllegalStateException("Monthly behavior is only available for commande pipelines");
        }

        String budgetCode = series.getGroupKey();

        List<Document> records = matchingRecords(tenantId, pipelineId, seriesId, budgetCode);

        int currentYear = java.time.Year.now(ZoneId.systemDefault()).getValue();
        List<Integer> historicalYears = historicalYears(records, currentYear);
        int divisor = Math.max(1, historicalYears.size());
        List<Map<String, Object>> months = new ArrayList<>();
        for (int month = 1; month <= 12; month++) {
            months.add(monthlyRow(records, currentYear, divisor, month));
        }

        return Map.of(
                "seriesId", seriesId,
                "pipelineId", pipelineId,
                "budgetCode", budgetCode,
                "budgetLabel", series.getGroupLabel() != null ? series.getGroupLabel() : budgetCode,
                "monthlyBehavior", months
        );
    }

    private List<Document> matchingRecords(UUID tenantId, UUID pipelineId, UUID seriesId, String budgetCode) {
        return documentRepository.findAllByTenantIdAndPipelineIdAndRecordTypeAndIgnoredFalse(
                tenantId, pipelineId, RecordType.COMMANDE).stream()
                .filter(c -> Objects.equals(c.getSeriesId(), seriesId)
                        || Objects.equals(c.getGroupKey(), budgetCode))
                .toList();
    }

    private List<Integer> historicalYears(List<Document> records, int currentYear) {
        return records.stream()
                .map(Document::getDate)
                .filter(Objects::nonNull)
                .map(java.time.LocalDate::getYear)
                .filter(y -> y < currentYear)
                .distinct()
                .toList();
    }

    private Map<String, Object> monthlyRow(List<Document> records, int currentYear, int divisor, int month) {
        List<Document> hist = recordsForMonth(records, currentYear, month, false);
        List<Document> curr = recordsForMonth(records, currentYear, month, true);
        double histCount = hist.size() / (double) divisor;
        double histAmount = amountSum(hist) / divisor;
        double currentCount = curr.size();
        double currentAmount = amountSum(curr);
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("month", month);
        row.put("histCount", histCount);
        row.put("currentCount", currentCount);
        row.put("histAmount", histAmount);
        row.put("currentAmount", currentAmount);
        row.put("countRatio", ratio(currentCount, histCount));
        row.put("amountRatio", ratio(currentAmount, histAmount));
        row.put("countAlert", histCount > 0 && currentCount >= Math.max(histCount * 3, histCount + 5));
        row.put("amountAlert", histAmount > 0 && currentAmount >= histAmount * 1.75);
        return row;
    }

    private List<Document> recordsForMonth(List<Document> records, int currentYear, int month, boolean current) {
        return records.stream()
                .filter(c -> c.getDate() != null && yearMatches(c.getDate().getYear(), currentYear, current)
                        && c.getDate().getMonthValue() == month)
                .toList();
    }

    private boolean yearMatches(int year, int currentYear, boolean current) {
        return current ? year == currentYear : year < currentYear;
    }

    private double amountSum(List<Document> records) {
        return records.stream().mapToDouble(c -> c.getAmount() != null ? c.getAmount() : 0.0).sum();
    }

    private double ratio(double current, double historical) {
        return historical > 0 ? Math.round((current / historical) * 10.0) / 10.0 : 0;
    }

}
