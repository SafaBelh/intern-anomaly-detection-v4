package com.anomaly.detection.engine.run;

import com.anomaly.detection.document.dto.DocumentDTO;
import com.anomaly.detection.pipeline.entity.PipelineRunLog;
import com.anomaly.detection.pipeline.enums.PipelineRunLogStatus;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import static com.anomaly.detection.common.util.NumberUtil.parseFlexibleAmount;
import static com.anomaly.detection.common.util.StringUtil.firstNonBlank;

@Component
public class RunLogFactory {

    private static final String KEY_GROUP_KEY = "group_key";
    private static final String KEY_SOURCE_KEY = "source_key";

    private final ObjectMapper objectMapper;

    public RunLogFactory(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @SuppressWarnings("unchecked")
    public PipelineRunLog buildLog(UUID runId, UUID tenantId, Object data, PipelineRunLogStatus status, String reason) {
        PipelineRunLog logEntry = new PipelineRunLog();
        logEntry.setRunId(runId);
        logEntry.setTenantId(tenantId);
        logEntry.setStatus(status);
        logEntry.setReason(reason);

        if (data instanceof Map) {
            Map<String, String> raw = (Map<String, String>) data;
            logEntry.setRawSummary(firstNonBlank(raw.get(KEY_GROUP_KEY), raw.get(KEY_SOURCE_KEY), "record") + " - " + raw.getOrDefault("amount", "0"));
        } else if (data instanceof DocumentDTO dto) {
            logEntry.setRawSummary(dto.getGroupKey() + " - " + dto.getAmount());
        }

        return logEntry;
    }

    public PipelineRunLog buildDetailedLog(UUID runId, UUID tenantId, DocumentDTO dto,
            PipelineRunLogStatus status, String category, String reason) {
        PipelineRunLog log = new PipelineRunLog();
        log.setRunId(runId);
        log.setTenantId(tenantId);
        log.setStatus(status);
        log.setCategory(category);
        log.setReason(reason);
        log.setGroupKey(dto != null ? dto.getGroupKey() : null);
        log.setAmount(dto != null ? dto.getAmount() : null);
        log.setDocumentDate(dto != null ? dto.getDate() : null);
        if (dto != null && dto.getExtraFields() != null) {
            try { log.setRawDataJson(objectMapper.writeValueAsString(dto.getExtraFields())); }
            catch (Exception _) { /* serialization failed; leave raw JSON unset */ }
        }
        if (dto != null) log.setRawSummary(dto.getGroupKey() + " — " + dto.getAmount());
        return log;
    }

    public PipelineRunLog buildStructuredLog(UUID runId, UUID tenantId, Map<String, String> raw,
                                             PipelineRunLogStatus status, String category, String reason) {
        PipelineRunLog log = new PipelineRunLog();
        log.setRunId(runId);
        log.setTenantId(tenantId);
        log.setStatus(status);
        log.setCategory(category);
        log.setReason(reason);
        log.setGroupKey(firstNonBlank(raw.get(KEY_GROUP_KEY), raw.get(KEY_SOURCE_KEY)));
        log.setAmount(parseFlexibleAmount(raw.get("amount")));
        log.setDocumentDate(parseDate(firstNonBlank(raw.get("document_date"), raw.get("date"))));
        try { log.setRawDataJson(objectMapper.writeValueAsString(raw)); } catch (Exception _) { /* serialization failed; leave raw JSON unset */ }
        log.setRawSummary(firstNonBlank(raw.get(KEY_SOURCE_KEY), raw.get(KEY_GROUP_KEY), "record"));
        return log;
    }

    private LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) return null;
        try { return LocalDate.parse(value.substring(0, Math.min(10, value.length()))); }
        catch (Exception _) { return null; }
    }
}
