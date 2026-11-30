package com.anomaly.detection.pipeline.service;

import com.anomaly.detection.alert.service.AlertService;
import com.anomaly.detection.common.exception.InvalidDocumentException;
import com.anomaly.detection.common.util.JsonUtil;
import com.anomaly.detection.config.TenantContext;
import com.anomaly.detection.document.entity.Document;
import com.anomaly.detection.document.mapper.DocumentMapper;
import com.anomaly.detection.document.enums.DocumentStatus;
import com.anomaly.detection.document.dto.DocumentDTO;
import com.anomaly.detection.document.repository.DocumentRepository;
import com.anomaly.detection.engine.python.DetectResponse;
import com.anomaly.detection.engine.record.TypedRecordSupport;
import com.anomaly.detection.pipeline.dto.config.ExtraFieldDTO;
import com.anomaly.detection.pipeline.dto.config.FieldMappingDTO;
import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import com.anomaly.detection.series.entity.Anomaly;
import com.anomaly.detection.series.mapper.AnomalyMapper;
import com.anomaly.detection.series.entity.Series;
import com.anomaly.detection.series.repository.AnomalyRepository;
import com.anomaly.detection.series.service.DetectionService;
import com.anomaly.detection.series.service.SeriesService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class PipelineDocumentService {

    private static final Logger log = LoggerFactory.getLogger(PipelineDocumentService.class);

    private final DetectionService detectionService;
    private final AlertService alertService;
    private final SeriesService seriesService;
    private final DocumentMapper documentMapper;
    private final ObjectMapper objectMapper;
    private final DocumentRepository documentRepository;
    private final AnomalyRepository anomalyRepository;
    private final AnomalyMapper anomalyMapper;
    private final PipelineConfigService configService;
    private final TypedRecordSupport typedRecordSupport;

    public PipelineDocumentService(DetectionService detectionService,
                                   AlertService alertService,
                                   SeriesService seriesService,
                                   DocumentMapper documentMapper,
                                   ObjectMapper objectMapper,
                                   DocumentRepository documentRepository,
                                   AnomalyRepository anomalyRepository,
                                   AnomalyMapper anomalyMapper,
                                   PipelineConfigService configService,
                                   TypedRecordSupport typedRecordSupport) {
        this.typedRecordSupport = typedRecordSupport;
        this.detectionService = detectionService;
        this.alertService = alertService;
        this.seriesService = seriesService;
        this.documentMapper = documentMapper;
        this.objectMapper = objectMapper;
        this.documentRepository = documentRepository;
        this.anomalyRepository = anomalyRepository;
        this.anomalyMapper = anomalyMapper;
        this.configService = configService;
    }

    DetectResponse checkDocument(UUID pipelineId, DocumentDTO dto) {
        UUID tenantId = TenantContext.getTenantId();
        Pipeline pipeline = configService.loadPipeline(pipelineId, tenantId);
        PipelineConfigDTO config = configService.deserializeConfig(pipeline);
        List<String> groupCols = effectiveGroupCols(config);

        // Widget/ERP callers send only dimension values (extraFields) — build the group key/label
        // from the config the SAME way import does, so it resolves to the stored series.
        if ((dto.getGroupKey() == null || dto.getGroupKey().isBlank()) && dto.getExtraFields() != null) {
            dto.setGroupKey(typedRecordSupport.buildConfiguredGroupKey(dto.getExtraFields(), config));
            if (dto.getGroupLabel() == null || dto.getGroupLabel().isBlank()) {
                dto.setGroupLabel(typedRecordSupport.buildConfiguredGroupLabel(dto.getExtraFields(), config));
            }
        }
        validateDocumentFields(dto);

        Optional<Series> seriesOpt = seriesService.resolveForDocument(
                tenantId, pipelineId,
                dto.getGroupKey(),
                dto.getExtraFields(), groupCols);

        if (seriesOpt.isEmpty()) {
            log.warn("No active series found for groupKey={} groupLabel={} pipeline={}",
                    dto.getGroupKey(), dto.getGroupLabel(), pipelineId);
            return DetectResponse.fallback();
        }

        return detectionService.score(dto, seriesOpt.get());
    }

    // The input contract an external ERP must fill to score a document, derived from the tenant's
    // invoice pipeline config: amount, date, optional status, then one field per grouping dimension
    // (the dimension values identify the series the document is scored against).
    List<Map<String, Object>> scoreCheckSchema(UUID pipelineId) {
        UUID tenantId = TenantContext.getTenantId();
        Pipeline pipeline = configService.loadPipeline(pipelineId, tenantId);
        PipelineConfigDTO config = configService.deserializeConfig(pipeline);
        List<Map<String, Object>> fields = new ArrayList<>();
        fields.add(scoreField("amount", "Montant", "number", true, false));
        fields.add(scoreField("date", "Date", "date", true, false));
        FieldMappingDTO fm = config.getFieldMapping();
        if (fm != null && fm.getStatus() != null && !fm.getStatus().isBlank()) {
            fields.add(scoreField("status", "Statut", "text", false, false));
        }
        // All configured dimensions, mirroring what was selected when the pipeline was built:
        // series group-by columns (required — they resolve the series), then budget-axis columns
        // and any extra captured columns (optional context, e.g. supplier/fournisseur).
        java.util.Set<String> seen = new java.util.LinkedHashSet<>();
        for (String col : effectiveGroupCols(config)) {
            if (col == null || col.isBlank() || !seen.add(col.toLowerCase())) continue;
            fields.add(scoreField(col, typedRecordSupport.axisLabel(config, col), "text", true, true));
        }
        if (config.getBudgetAxisCols() != null) {
            for (String col : config.getBudgetAxisCols()) {
                if (col == null || col.isBlank() || !seen.add(col.toLowerCase())) continue;
                fields.add(scoreField(col, typedRecordSupport.axisLabel(config, col), "text", false, true));
            }
        }
        if (config.getExtraFields() != null) {
            for (ExtraFieldDTO extra : config.getExtraFields()) {
                if (extra == null || extra.getColumn() == null || extra.getColumn().isBlank()) continue;
                if (!seen.add(extra.getColumn().toLowerCase())) continue;
                String label = (extra.getAlias() != null && !extra.getAlias().isBlank())
                        ? extra.getAlias() : typedRecordSupport.axisLabel(config, extra.getColumn());
                fields.add(scoreField(extra.getColumn(), label, "text", false, true));
            }
        }
        return fields;
    }

    private static Map<String, Object> scoreField(String name, String label, String type, boolean required, boolean dimension) {
        Map<String, Object> field = new LinkedHashMap<>();
        field.put("name", name);
        field.put("label", label);
        field.put("type", type);
        field.put("required", required);
        field.put("dimension", dimension);
        return field;
    }

    DocumentDTO confirmDocument(UUID pipelineId, DocumentDTO dto) {
        UUID tenantId = TenantContext.getTenantId();
        validateDocumentFields(dto);

        Pipeline pipeline = configService.loadPipeline(pipelineId, tenantId);
        PipelineConfigDTO config = configService.deserializeConfig(pipeline);
        List<String> groupCols = effectiveGroupCols(config);

        Optional<Series> seriesOpt = seriesService.resolveForDocument(
                tenantId, pipelineId,
                dto.getGroupKey(),
                dto.getExtraFields(), groupCols);

        if (seriesOpt.isEmpty()) {
            throw new InvalidDocumentException(
                    "No active series found for group key: " + dto.getGroupKey());
        }

        Series series = seriesOpt.get();
        String sourceKey = dto.getSourceKey() != null && !dto.getSourceKey().isBlank()
                ? dto.getSourceKey().trim()
                : Document.fingerprint(dto.getGroupKey(), dto.getAmount(), dto.getDate());
        dto.setSourceKey(sourceKey);
        Optional<Document> existingOpt = documentRepository.findByTenantIdAndPipelineIdAndSourceKey(
                tenantId, pipelineId, sourceKey);

        if (existingOpt.isPresent()) {
            Document existing = existingOpt.get();

            if ("ACCOUNTING_POSTING".equals(dto.getSource()) && !existing.isFinal()) {
                existing.setFinal(true);
                existing.setValidationDate(java.time.Instant.now());
                existing.setSource("ACCOUNTING_POSTING");

                log.info("Manual Document finalised (open -> final) for id={}", existing.getId());

                dto.setId(existing.getId());
                dto.setStatus(existing.getStatus());
                dto.setSeriesId(series.getId());
                dto.setIsFinal(true);
            } else {
                return documentMapper.toDTO(existing);
            }
        }

        DetectResponse response = detectionService.score(dto, series);
        DocumentStatus status = response.getScore() > 0 ? DocumentStatus.ANOMALY : DocumentStatus.ACTIVE;

        if (dto.getIsFinal() == null) dto.setIsFinal(false);
        if (dto.getSource() == null) dto.setSource("WORKFLOW_IMPORT");

        Document documentEntity = documentMapper.toEntity(dto);
        documentEntity.setTenantId(tenantId);
        documentEntity.setPipelineId(pipelineId);
        documentEntity.setCreatedBy("manual");
        documentEntity.setStatus(status);
        documentEntity.setSeriesId(series.getId());
        documentEntity.setExtraData(JsonUtil.write(objectMapper, dto.getExtraFields()));
        documentEntity.setSourceStatus(dto.getSourceStatus());
        documentEntity.setSource(dto.getSource());
        if (Boolean.TRUE.equals(dto.getIsFinal())) {
            documentEntity.setValidationDate(java.time.Instant.now());
        } else {
            documentEntity.setReceivedDate(java.time.Instant.now());
        }

        Document savedDocument = documentRepository.save(documentEntity);

        if (response.getScore() > 0) {
            Anomaly anomaly = anomalyMapper.toEntity(response);
            anomaly.setTenantId(tenantId);
            anomaly.setDocumentId(savedDocument.getId());
            anomaly.setSeriesId(series.getId());
            anomalyRepository.save(anomaly);

            alertService.createIfNeeded(anomaly, savedDocument, dto.getAmount(), tenantId, pipelineId);
            log.info("Manual Document detected as ANOMALY: id={} score={}", savedDocument.getId(), response.getScore());
        } else {
            log.info("Manual Document OK: id={}", savedDocument.getId());
        }

        dto.setId(savedDocument.getId());
        dto.setStatus(status);
        dto.setSeriesId(series.getId());
        return dto;
    }

    private void validateDocumentFields(DocumentDTO dto) {
        if (dto.getGroupKey() == null || dto.getGroupKey().isBlank())
            throw new InvalidDocumentException("groupKey is required");
        if (dto.getAmount() == null || dto.getAmount() <= 0)
            throw new InvalidDocumentException("amount must be > 0");
        if (dto.getDate() == null)
            throw new InvalidDocumentException("date is required");
    }

    private List<String> effectiveGroupCols(PipelineConfigDTO config) {
        if (config.getGroupByCols() != null && !config.getGroupByCols().isEmpty()) return config.getGroupByCols();
        if (config.getGroupCols() != null) return config.getGroupCols();
        return List.of();
    }
}
