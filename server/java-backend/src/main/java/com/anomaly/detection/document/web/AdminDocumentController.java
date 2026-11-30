package com.anomaly.detection.document.web;

import com.anomaly.detection.document.dto.DocumentDTO;
import com.anomaly.detection.dashboard.service.AdminService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import java.util.UUID;

@RestController
@RequestMapping("/admin/documents")
@PreAuthorize("hasAuthority('ADMIN')")
public class AdminDocumentController {

    private final AdminService adminService;

    public AdminDocumentController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping
    public ResponseEntity<Page<DocumentDTO>> getAll(Pageable pageable) {
        return ResponseEntity.ok(adminService.getAllDocuments(pageable));
    }

    @GetMapping("/{id}")
    public ResponseEntity<DocumentDTO> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(adminService.getDocumentById(id));
    }

    @GetMapping("/tenant/{tenantId}")
    public ResponseEntity<Page<DocumentDTO>> getByTenant(@PathVariable UUID tenantId, Pageable pageable) {
        return ResponseEntity.ok(adminService.getDocumentsByTenant(tenantId, pageable));
    }
}
