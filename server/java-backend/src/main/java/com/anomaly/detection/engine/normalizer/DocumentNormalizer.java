package com.anomaly.detection.engine.normalizer;

import com.anomaly.detection.document.dto.DocumentDTO;
import com.anomaly.detection.document.entity.Document;
import com.anomaly.detection.pipeline.dto.config.ExtraFieldDTO;
import com.anomaly.detection.pipeline.dto.config.FieldMappingDTO;
import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import com.anomaly.detection.engine.record.TypedRecordSupport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;

import static com.anomaly.detection.common.util.NumberUtil.parseFlexibleAmount;

@Component
public class DocumentNormalizer {

    private static final Logger log = LoggerFactory.getLogger(DocumentNormalizer.class);
    private final TypedRecordSupport typedRecordSupport;

    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
            DateTimeFormatter.ofPattern("yyyy-MM-dd"),
            DateTimeFormatter.ofPattern("dd/MM/yyyy"),
            DateTimeFormatter.ofPattern("MM/dd/yyyy"),
            DateTimeFormatter.ofPattern("dd-MM-yyyy"),
            DateTimeFormatter.ofPattern("yyyy/MM/dd"),
            DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH)
    );

    public DocumentNormalizer(TypedRecordSupport typedRecordSupport) {
        this.typedRecordSupport = typedRecordSupport;
    }

    public NormalizationResult normalizeAll(List<Map<String, String>> rawRows, PipelineConfigDTO config) {
        NormalizationResult result = new NormalizationResult();

        for (int i = 0; i < rawRows.size(); i++) {
            Map<String, String> raw = rawRows.get(i);
            try {
                DocumentDTO dto = normalize(raw, config);
                result.getValidDocuments().add(dto);
            } catch (NormalizationSkipException e) {
                log.warn("Row {} skipped: {}", i, e.getMessage());
                result.getSkippedRows().add(new NormalizationResult.SkippedRow(raw, e.getMessage(), i + 1));
            }
        }

        log.info("Normalization complete — {} valid, {} skipped",
                result.getValidDocuments().size(), result.getSkippedRows().size());
        return result;
    }

    public DocumentDTO normalize(Map<String, String> raw, PipelineConfigDTO config) {
        FieldMappingDTO mapping = config.getFieldMapping();

        Map<String, String> row = typedRecordSupport.caseInsensitiveView(raw);
        boolean orderRecord = typedRecordSupport.isOrderRecord(config);
        String groupKey = requireGroupKey(row, config);
        Double amount = requireAmount(row, mapping, groupKey);
        LocalDate date = requireDate(row, mapping, config, groupKey);
        String groupLabel = typedRecordSupport.buildConfiguredGroupLabel(row, config);
        String sourceStatus = resolveSourceStatus(row, config, mapping);
        Map<String, String> extraFields = extraFields(row, config, orderRecord, sourceStatus);
        String sourceKey = sourceKey(row, config, groupKey, amount, date);

        DocumentDTO dto = new DocumentDTO();
        dto.setGroupKey(groupKey);
        dto.setGroupLabel(groupLabel);
        dto.setSourceKey(sourceKey);
        dto.setSourceStatus(sourceStatus);
        dto.setBudgetAxisKey(typedRecordSupport.buildBudgetAxisKey(row, config));
        dto.setAmount(amount);
        dto.setDate(date);
        dto.setExtraFields(extraFields);
        return dto;
    }

    private String requireGroupKey(Map<String, String> row, PipelineConfigDTO config) {
        String groupKey = typedRecordSupport.buildConfiguredGroupKey(row, config);
        if (groupKey == null || groupKey.isBlank()) {
            throw new NormalizationSkipException("group key is null or blank");
        }
        return groupKey;
    }

    private Double requireAmount(Map<String, String> row, FieldMappingDTO mapping, String groupKey) {
        String amountRaw = typedRecordSupport.resolve(row, "amount", mapping.getAmount());
        if (amountRaw == null || amountRaw.isBlank()) {
            throw new NormalizationSkipException("amount is null or blank for group key: " + groupKey);
        }
        Double amount = parseFlexibleAmount(amountRaw);
        if (amount == null || amount <= 0) {
            throw new NormalizationSkipException("amount invalid or <= 0: '" + amountRaw + "' for group key: " + groupKey);
        }
        return amount;
    }

    private LocalDate requireDate(Map<String, String> row, FieldMappingDTO mapping, PipelineConfigDTO config, String groupKey) {
        String dateRaw = typedRecordSupport.resolve(row, "document_date", mapping.getDate());
        if (dateRaw == null || dateRaw.isBlank()) dateRaw = typedRecordSupport.trimOrNull(row.get("date"));
        if (dateRaw == null || dateRaw.isBlank()) {
            throw new NormalizationSkipException("date is null or blank for group key: " + groupKey);
        }
        LocalDate date = parseDate(dateRaw);
        if (date == null) {
            throw new NormalizationSkipException("date unparseable: '" + dateRaw + "' for group key: " + groupKey);
        }
        validateImportWindow(date, config);
        return date;
    }

    private void validateImportWindow(LocalDate date, PipelineConfigDTO config) {
        if (config.getImportStartDate() != null && date.isBefore(config.getImportStartDate())) {
            throw new NormalizationSkipException("date " + date + " is before configured import start date: " + config.getImportStartDate());
        }
        if (config.getImportEndDate() != null && date.isAfter(config.getImportEndDate())) {
            throw new NormalizationSkipException("date " + date + " is after configured import end date: " + config.getImportEndDate());
        }
    }

    private Map<String, String> extraFields(Map<String, String> row, PipelineConfigDTO config,
            boolean orderRecord, String sourceStatus) {
        if (orderRecord) return typedRecordSupport.orderExtraFields(row, config);
        Map<String, String> extraFields = new HashMap<>();
        addSourceStatus(extraFields, config, sourceStatus);
        addConfiguredExtraFields(extraFields, row, config);
        return extraFields;
    }

    private void addSourceStatus(Map<String, String> extraFields, PipelineConfigDTO config, String sourceStatus) {
        if (config.getImportStatusColumn() != null && sourceStatus != null) {
            extraFields.put(config.getImportStatusColumn(), sourceStatus.trim());
        }
    }

    private void addConfiguredExtraFields(Map<String, String> extraFields, Map<String, String> row, PipelineConfigDTO config) {
        if (config.getExtraFields() == null) return;
        for (ExtraFieldDTO extra : config.getExtraFields()) {
            String value = typedRecordSupport.resolve(row, extra.getAlias(), extra.getColumn());
            if (value != null && !value.isBlank()) {
                extraFields.put(extra.getAlias(), value.trim());
            }
        }
    }

    private String sourceKey(Map<String, String> row, PipelineConfigDTO config, String groupKey, Double amount, LocalDate date) {
        String sourceKey = typedRecordSupport.resolve(row, "source_key", config.getSourceKeyColumn());
        return sourceKey == null || sourceKey.isBlank() ? Document.fingerprint(groupKey, amount, date) : sourceKey;
    }

    private LocalDate parseDate(String raw) {
        String trimmed = raw.trim();
        for (DateTimeFormatter fmt : DATE_FORMATS) {
            try {
                return LocalDate.parse(trimmed, fmt);
            } catch (DateTimeParseException _) { /* unparseable with this formatter; try the next date format */ }
        }
        return null;
    }

    private String resolveSourceStatus(Map<String, String> row, PipelineConfigDTO config, FieldMappingDTO mapping) {
        String status = null;
        if (config.getImportStatusColumn() != null && !config.getImportStatusColumn().isBlank()) {
            status = typedRecordSupport.resolve(row, "source_status", config.getImportStatusColumn());
        }
        if ((status == null || status.isBlank()) && mapping != null) {
            status = typedRecordSupport.resolve(row, "source_status", mapping.getStatus());
        }
        if (status == null || status.isBlank()) {
            status = typedRecordSupport.trimOrNull(row.get("status"));
        }
        return status != null && !status.isBlank() ? status.trim() : null;
    }

    public static class NormalizationSkipException extends RuntimeException {
        public NormalizationSkipException(String message) {
            super(message);
        }
    }
}
