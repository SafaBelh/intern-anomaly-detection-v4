package com.anomaly.detection.pipeline.web;

import com.anomaly.detection.pipeline.dto.PipelineRunLogDTO;
import com.anomaly.detection.pipeline.entity.PipelineRunLog;
import com.anomaly.detection.pipeline.repository.PipelineRunLogRepository;
import com.anomaly.detection.config.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/pipelines/{pipelineId}/runs/{runId}/logs")
public class PipelineRunLogController {

    private final PipelineRunLogRepository repository;

    public PipelineRunLogController(PipelineRunLogRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    public ResponseEntity<Page<PipelineRunLogDTO>> getLogs(
            @PathVariable UUID pipelineId,
            @PathVariable UUID runId,
            @RequestParam(required = false) String category,
            @PageableDefault(size = 50) Pageable pageable) {
        UUID tenantId = TenantContext.getTenantId();
        Page<PipelineRunLog> logs;
        if (category != null && !category.isBlank()) {
            List<String> categories = Arrays.asList(category.split(","));
            logs = repository.findAllByRunIdAndTenantIdAndCategoryIn(runId, tenantId, categories, pageable);
        } else {
            logs = repository.findAllByRunIdAndTenantIdOrderByCreatedAtAsc(runId, tenantId, pageable);
        }
        return ResponseEntity.ok(logs.map(this::toDTO));
    }

    @GetMapping("/summary")
    public ResponseEntity<Map<String, Object>> getSummary(
            @PathVariable UUID pipelineId,
            @PathVariable UUID runId) {
        UUID tenantId = TenantContext.getTenantId();
        List<Object[]> counts = repository.countByCategory(runId, tenantId);
        Map<String, Object> byCategory = new LinkedHashMap<>();
        for (Object[] row : counts) {
            byCategory.put((String) row[0], row[1]);
        }
        long imported = repository.countImportedByRunId(runId, tenantId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("total", byCategory.values().stream().mapToLong(v -> ((Number) v).longValue()).sum());
        result.put("byCategory", byCategory);
        result.put("imported", imported);
        return ResponseEntity.ok(result);
    }

    private PipelineRunLogDTO toDTO(PipelineRunLog entity) {
        PipelineRunLogDTO dto = new PipelineRunLogDTO();
        dto.setId(entity.getId());
        dto.setRunId(entity.getRunId());
        dto.setTenantId(entity.getTenantId());
        dto.setRawSummary(entity.getRawSummary());
        dto.setStatus(entity.getStatus());
        dto.setReason(entity.getReason());
        dto.setCreatedAt(entity.getCreatedAt());
        dto.setCategory(entity.getCategory());
        dto.setGroupKey(entity.getGroupKey());
        dto.setAmount(entity.getAmount());
        if (entity.getDocumentDate() != null) dto.setDocumentDate(entity.getDocumentDate());
        dto.setRawDataJson(entity.getRawDataJson());
        if (entity.getErrorsJson() != null) {
            try {
                tools.jackson.databind.ObjectMapper om = new tools.jackson.databind.ObjectMapper();
                dto.setErrors(om.readValue(entity.getErrorsJson(), new tools.jackson.core.type.TypeReference<List<com.anomaly.detection.pipeline.dto.PipelineRunError>>() {}));
            } catch (Exception _) { /* malformed errors JSON; leave errors unset */ }
        }
        return dto;
    }
}
