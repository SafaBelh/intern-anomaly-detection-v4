package com.anomaly.detection.engine.run;

import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.pipeline.entity.PipelineRun;
import com.anomaly.detection.pipeline.entity.PipelineRunLog;
import com.anomaly.detection.pipeline.enums.PipelineRunStatus;
import com.anomaly.detection.pipeline.repository.PipelineRepository;
import com.anomaly.detection.pipeline.repository.PipelineRunLogRepository;
import com.anomaly.detection.pipeline.repository.PipelineRunRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Component
public class RunFinalizer {

    private static final Logger log = LoggerFactory.getLogger(RunFinalizer.class);

    private final PipelineRunLogRepository pipelineRunLogRepository;
    private final PipelineRepository pipelineRepository;
    private final PipelineRunRepository pipelineRunRepository;

    private record CursorColumns(String keyCol, String dateCol) {}
    private record CursorPosition(java.time.LocalDate date, String key) {}

    public RunFinalizer(PipelineRunLogRepository pipelineRunLogRepository,
                        PipelineRepository pipelineRepository,
                        PipelineRunRepository pipelineRunRepository) {
        this.pipelineRunLogRepository = pipelineRunLogRepository;
        this.pipelineRepository = pipelineRepository;
        this.pipelineRunRepository = pipelineRunRepository;
    }

    private static String firstPresent(Map<String, String> row, String primary, String fallback) {
        String v = row.get(primary);
        if (v == null && primary != null) v = row.get(primary.toLowerCase());
        if (v == null) v = row.get(fallback);
        return v;
    }

    public void finishSuccess(SuccessContext context) {

        flushAuditBatch(context.auditBatch);

        context.pipeline.setLastRunAt(Instant.now());
        advanceCursor(context);
        pipelineRepository.save(context.pipeline);

        context.run.setStatus(PipelineRunStatus.SUCCESS);
        context.run.setFinishedAt(Instant.now());
        context.run.setDocumentsImported(context.imported);
        context.run.setDocumentsSkipped(context.totalSkipped + context.qualificationDropped);
        context.run.setDocumentsDuplicates(context.dedupSkipped);
        context.run.setDocumentsFiltered(context.statusSkipped);
        context.run.setAnomaliesDetected(context.anomalies);
        context.run.setAlertsCreated(context.alerts);
        pipelineRunRepository.save(context.run);

        log.info("Pipeline run SUCCESS: imported={} skipped={} (norm={} qual={}) duplicates={} filtered={} anomalies_scored={} alerts_created={}",
                context.imported, context.totalSkipped + context.qualificationDropped, context.totalSkipped,
                context.qualificationDropped, context.dedupSkipped, context.statusSkipped, context.anomalies, context.alerts);
    }

    private void flushAuditBatch(List<PipelineRunLog> auditBatch) {
        if (!auditBatch.isEmpty()) {
            pipelineRunLogRepository.saveAll(auditBatch);
            log.debug("Flushed {} audit log entries in batch", auditBatch.size());
        }
    }

    private void advanceCursor(SuccessContext context) {
        if (!context.incrementalCursor || context.rawRows.isEmpty()) return;
        CursorColumns columns = cursorColumns(context.config);
        try {
            CursorPosition position = findCursorPosition(context.rawRows, columns);
            if (position != null) {
                applyCursorPosition(context.pipeline, position);
            } else {
                log.warn("Pipeline {} cursor NOT advanced: no fetched row carries both date ({}) and key ({}) - keeping previous cursor",
                        context.pipeline.getId(), columns.dateCol(), columns.keyCol());
            }
        } catch (Exception cursorErr) {
            log.warn("Pipeline {} cursor advance failed ({}) - keeping previous cursor (manual reset may be required)",
                    context.pipeline.getId(), cursorErr.getMessage());
        }
    }

    private CursorColumns cursorColumns(com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO config) {
        String keyCol = config != null && config.getSourceKeyColumn() != null && !config.getSourceKeyColumn().isBlank()
                ? config.getSourceKeyColumn() : "source_key";
        String dateCol = config != null && config.getFieldMapping() != null
                && config.getFieldMapping().getDate() != null && !config.getFieldMapping().getDate().isBlank()
                ? config.getFieldMapping().getDate() : "document_date";
        return new CursorColumns(keyCol, dateCol);
    }

    private CursorPosition findCursorPosition(List<Map<String, String>> rawRows, CursorColumns columns) {
        for (int i = rawRows.size() - 1; i >= 0; i--) {
            CursorPosition position = cursorPosition(rawRows.get(i), columns);
            if (position != null) return position;
        }
        return null;
    }

    private CursorPosition cursorPosition(Map<String, String> row, CursorColumns columns) {
        String dateVal = firstPresent(row, columns.dateCol(), "document_date");
        String keyVal = firstPresent(row, columns.keyCol(), "source_key");
        if (dateVal != null && dateVal.length() >= 10 && keyVal != null && !keyVal.isBlank()) {
            return new CursorPosition(java.time.LocalDate.parse(dateVal.substring(0, 10)), keyVal);
        }
        return null;
    }

    private void applyCursorPosition(Pipeline pipeline, CursorPosition position) {
        pipeline.setLastCursorDate(position.date());
        pipeline.setLastCursorKey(position.key());
        log.info("Pipeline {} cursor advanced to (date={}, key={})", pipeline.getId(), position.date(), position.key());
    }

    public static final class SuccessContext {
        private Pipeline pipeline;
        private PipelineRun run;
        private List<PipelineRunLog> auditBatch;
        private boolean incrementalCursor;
        private List<Map<String, String>> rawRows;
        private com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO config;
        private int imported;
        private int totalSkipped;
        private int qualificationDropped;
        private int dedupSkipped;
        private int statusSkipped;
        private int anomalies;
        private int alerts;

        public SuccessContext pipeline(Pipeline pipeline) { this.pipeline = pipeline; return this; }
        public SuccessContext run(PipelineRun run) { this.run = run; return this; }
        public SuccessContext auditBatch(List<PipelineRunLog> auditBatch) { this.auditBatch = auditBatch; return this; }
        public SuccessContext incrementalCursor(boolean incrementalCursor) { this.incrementalCursor = incrementalCursor; return this; }
        public SuccessContext rawRows(List<Map<String, String>> rawRows) { this.rawRows = rawRows; return this; }
        public SuccessContext config(com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO config) { this.config = config; return this; }
        public SuccessContext imported(int imported) { this.imported = imported; return this; }
        public SuccessContext totalSkipped(int totalSkipped) { this.totalSkipped = totalSkipped; return this; }
        public SuccessContext qualificationDropped(int qualificationDropped) { this.qualificationDropped = qualificationDropped; return this; }
        public SuccessContext dedupSkipped(int dedupSkipped) { this.dedupSkipped = dedupSkipped; return this; }
        public SuccessContext statusSkipped(int statusSkipped) { this.statusSkipped = statusSkipped; return this; }
        public SuccessContext anomalies(int anomalies) { this.anomalies = anomalies; return this; }
        public SuccessContext alerts(int alerts) { this.alerts = alerts; return this; }
    }
}
