package com.anomaly.detection.engine.run;

import com.anomaly.detection.document.dto.DocumentDTO;
import java.time.ZoneId;
import com.anomaly.detection.pipeline.entity.PipelineRunLog;
import com.anomaly.detection.pipeline.enums.PipelineRunLogStatus;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class GroupQualifier {

    private final RunLogFactory runLogFactory;

    public GroupQualifier(RunLogFactory runLogFactory) {
        this.runLogFactory = runLogFactory;
    }

    public Result qualify(List<DocumentDTO> documentDTOs, UUID runId, UUID tenantId, List<PipelineRunLog> auditBatch) {
        DropCounters counters = new DropCounters();
        List<DocumentDTO> qualifiedDocuments = new ArrayList<>();

        java.time.LocalDate anchor = anchorDate(documentDTOs);

        for (Map.Entry<String, List<DocumentDTO>> entry : groupByGroupKey(documentDTOs).entrySet()) {
            qualifyGroup(entry.getValue(), runId, tenantId, auditBatch, qualifiedDocuments, counters, anchor);
        }
        return new Result(qualifiedDocuments, counters.singleDocumentDropped, counters.inactiveGroupDropped);
    }

    private java.time.LocalDate anchorDate(List<DocumentDTO> documentDTOs) {
        java.time.LocalDate today = java.time.LocalDate.now(ZoneId.systemDefault());
        return documentDTOs.stream()
            .map(DocumentDTO::getDate)
            .filter(java.util.Objects::nonNull)
            .max(java.time.LocalDate::compareTo)
            .filter(d -> d.isBefore(today))
            .orElse(today);
    }

    private void qualifyGroup(List<DocumentDTO> groupDocuments, UUID runId, UUID tenantId,
            List<PipelineRunLog> auditBatch, List<DocumentDTO> qualifiedDocuments,
            DropCounters counters, java.time.LocalDate anchor) {
        if (groupDocuments.size() == 1) {
            qualifySingleDocument(groupDocuments.get(0), runId, tenantId, auditBatch, qualifiedDocuments, counters, anchor);
            return;
        }
        java.time.LocalDate latestDate = latestDate(groupDocuments);
        if (latestDate != null && latestDate.isBefore(anchor.minusYears(3))) {
            counters.inactiveGroupDropped++;
            addInactiveGroupLogs(groupDocuments, runId, tenantId, auditBatch, latestDate, anchor);
        } else {
            qualifiedDocuments.addAll(groupDocuments);
        }
    }

    private void qualifySingleDocument(DocumentDTO only, UUID runId, UUID tenantId,
            List<PipelineRunLog> auditBatch, List<DocumentDTO> qualifiedDocuments,
            DropCounters counters, java.time.LocalDate anchor) {
        if (only.getDate() != null && only.getDate().getYear() >= anchor.getYear() - 1) {
            qualifiedDocuments.add(only);
            auditBatch.add(runLogFactory.buildDetailedLog(runId, tenantId, only,
                PipelineRunLogStatus.SUCCESS, "SERIES_DECISION",
                "Nouveau groupe (1 document récent) — conservé pour traitement"));
        } else {
            counters.singleDocumentDropped++;
            auditBatch.add(runLogFactory.buildDetailedLog(runId, tenantId, only,
                PipelineRunLogStatus.SKIPPED, "SINGLE_DOCUMENT_GROUP",
                "Groupe écarté : 1 seul document — impossible de construire une série statistique"));
        }
    }

    private java.time.LocalDate latestDate(List<DocumentDTO> groupDocuments) {
        return groupDocuments.stream()
            .map(DocumentDTO::getDate)
            .filter(java.util.Objects::nonNull)
            .max(java.time.LocalDate::compareTo)
            .orElse(null);
    }

    private void addInactiveGroupLogs(List<DocumentDTO> groupDocuments, UUID runId, UUID tenantId,
            List<PipelineRunLog> auditBatch, java.time.LocalDate latestDate, java.time.LocalDate anchor) {
        for (DocumentDTO inv : groupDocuments) {
            auditBatch.add(runLogFactory.buildDetailedLog(runId, tenantId, inv,
                PipelineRunLogStatus.SKIPPED, "INACTIVE_GROUP",
                "Groupe inactif depuis " + latestDate + " (> 3 ans avant " + anchor + ") — écarté de l'analyse"));
        }
    }

    private Map<String, List<DocumentDTO>> groupByGroupKey(List<DocumentDTO> documents) {
        Map<String, List<DocumentDTO>> map = new java.util.LinkedHashMap<>();
        for (DocumentDTO inv : documents) {
            map.computeIfAbsent(inv.getGroupKey(), k -> new ArrayList<>()).add(inv);
        }
        return map;
    }

    public record Result(List<DocumentDTO> qualifiedDocuments, int singleDocumentDropped, int inactiveGroupDropped) {}

    private static final class DropCounters {
        private int singleDocumentDropped;
        private int inactiveGroupDropped;
    }
}
