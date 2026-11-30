package com.anomaly.detection.alert.web;
import com.anomaly.detection.alert.dto.AlertDTO;

import com.anomaly.detection.dashboard.service.AdminService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import java.util.UUID;

@RestController
@RequestMapping("/admin/alerts")
@PreAuthorize("hasAuthority('ADMIN')")
public class AdminAlertController {

    private final AdminService adminService;

    public AdminAlertController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping
    public ResponseEntity<Page<AlertDTO>> getAll(Pageable pageable) {
        return ResponseEntity.ok(adminService.getAllAlerts(pageable));
    }

    @GetMapping("/{id}")
    public ResponseEntity<AlertDTO> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(adminService.getAlertById(id));
    }

    @GetMapping("/tenant/{tenantId}")
    public ResponseEntity<Page<AlertDTO>> getByTenant(@PathVariable UUID tenantId, Pageable pageable) {
        return ResponseEntity.ok(adminService.getAlertsByTenant(tenantId, pageable));
    }
}
