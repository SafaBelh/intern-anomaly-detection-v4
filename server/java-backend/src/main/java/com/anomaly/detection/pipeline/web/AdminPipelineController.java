package com.anomaly.detection.pipeline.web;

import com.anomaly.detection.pipeline.dto.PipelineDTO;
import com.anomaly.detection.pipeline.dto.PipelineRunLogDTO;
import com.anomaly.detection.dashboard.service.AdminService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import java.util.UUID;

@RestController
@RequestMapping("/admin/pipelines")
@PreAuthorize("hasAuthority('ADMIN')")
public class AdminPipelineController {

    private final AdminService adminService;

    public AdminPipelineController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping
    public ResponseEntity<Page<PipelineDTO>> getAll(Pageable pageable) {
        return ResponseEntity.ok(adminService.getAllPipelines(pageable));
    }

    @GetMapping("/{id}")
    public ResponseEntity<PipelineDTO> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(adminService.getPipelineById(id));
    }

    @GetMapping("/tenant/{tenantId}")
    public ResponseEntity<Page<PipelineDTO>> getByTenant(@PathVariable UUID tenantId, Pageable pageable) {
        return ResponseEntity.ok(adminService.getPipelinesByTenant(tenantId, pageable));
    }

    @GetMapping("/runs/{runId}/logs")
    public ResponseEntity<Page<PipelineRunLogDTO>> getRunLogs(@PathVariable UUID runId, Pageable pageable) {
        return ResponseEntity.ok(adminService.getRunLogs(runId, pageable));
    }
}
