package com.anomaly.detection.document.web;

import com.anomaly.detection.document.dto.DocumentDTO;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.UUID;
import com.anomaly.detection.config.TenantContext;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import com.anomaly.detection.document.enums.DocumentStatus;
import com.anomaly.detection.document.enums.RecordType;
import com.anomaly.detection.document.service.DocumentService;

@RestController
@RequestMapping("/documents")
public class DocumentController {

    private final DocumentService documentService;

    public DocumentController(DocumentService documentService) {
        this.documentService = documentService;
    }

    private static final Logger log = LoggerFactory.getLogger(DocumentController.class);

    @GetMapping
    public ResponseEntity<Page<DocumentDTO>> getAllByTenant(
            @RequestParam(required = false) DocumentStatus status,
            @RequestParam(required = false) UUID pipelineId,
            @RequestParam(required = false) RecordType recordType,
            @RequestParam(required = false) String budgetAxisKey,
            @PageableDefault(size = 20) Pageable pageable) {
        UUID tenantId = TenantContext.getTenantId();
        log.info("Fetching documents for tenant {} (pipeline: {}) with status filter: {}",
                tenantId, pipelineId, status);
        return ResponseEntity.ok(documentService.getDocumentsByTenant(
                tenantId, pipelineId, status, recordType, budgetAxisKey, pageable));
    }

    @GetMapping("/{id}")
    public ResponseEntity<DocumentDTO> getById(@PathVariable UUID id) {
        UUID tenantId = TenantContext.getTenantId();
        return ResponseEntity.ok(documentService.getDocumentById(tenantId, id));
    }

    @GetMapping("/summary")
    public ResponseEntity<Map<String, Long>> getSummary(
            @RequestParam(required = false) UUID pipelineId) {
        UUID tenantId = TenantContext.getTenantId();
        return ResponseEntity.ok(documentService.getDocumentStatusSummary(tenantId, pipelineId));
    }

}
