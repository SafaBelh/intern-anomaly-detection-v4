package com.anomaly.detection.engine.run;

import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.document.repository.DocumentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

@Component
public class ImportCursorResolver {

    private static final Logger log = LoggerFactory.getLogger(ImportCursorResolver.class);

    private static final long RECONCILE_WINDOW_DAYS = 366;

    private final DocumentRepository documentRepository;

    public ImportCursorResolver(DocumentRepository documentRepository) {
        this.documentRepository = documentRepository;
    }

    public Result resolve(Pipeline pipeline, UUID tenantId, PipelineConfigDTO config) {

        boolean incrementalCursor = config.getSourceKeyColumn() != null
                && !config.getSourceKeyColumn().isBlank();
        java.time.LocalDate sinceDate;
        if (incrementalCursor) {
            sinceDate = pipeline.getLastCursorDate();
            config.setCursorKey(pipeline.getLastCursorKey());
        } else {
            sinceDate = documentRepository.findMaxDocumentDate(tenantId, pipeline.getId());
        }

        boolean tracksProvisional = config.getProvisionalStatuses() != null
                && !config.getProvisionalStatuses().isEmpty();
        if (sinceDate != null && tracksProvisional && !incrementalCursor) {
            java.time.LocalDate oldestProvisional = documentRepository.findOldestProvisionalDate(tenantId, pipeline.getId());
            if (oldestProvisional != null) {
                java.time.LocalDate floor = java.time.LocalDate.now(ZoneId.systemDefault()).minusDays(RECONCILE_WINDOW_DAYS);
                java.time.LocalDate recheckFrom = oldestProvisional.isBefore(floor) ? floor : oldestProvisional;
                if (recheckFrom.isBefore(sinceDate)) {
                    sinceDate = recheckFrom;
                    config.setCursorKey(null);
                    log.info("Pipeline {} re-checking provisional documents from {}", pipeline.getId(), sinceDate);
                }
            }
        }
        return new Result(incrementalCursor, sinceDate);
    }

    public record Result(boolean incrementalCursor, LocalDate sinceDate) {}
}
