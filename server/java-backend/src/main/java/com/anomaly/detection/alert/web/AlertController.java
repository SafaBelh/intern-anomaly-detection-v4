package com.anomaly.detection.alert.web;
import com.anomaly.detection.alert.service.AlertService;
import com.anomaly.detection.alert.dto.UpdateAlertStatusRequest;
import com.anomaly.detection.alert.dto.AlertDTO;

import com.anomaly.detection.config.TenantContext;
import com.anomaly.detection.alert.enums.AlertStatus;
import com.anomaly.detection.series.enums.AnomalyType;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/alerts")
public class AlertController {

    private final AlertService alertService;

    public AlertController(AlertService alertService) {
        this.alertService = alertService;
    }

    @GetMapping
    public ResponseEntity<Page<AlertDTO>> getByStatus(
            @RequestParam(required = false, defaultValue = "PENDING") AlertStatus status,
            @RequestParam(required = false) UUID pipelineId,
            @RequestParam(required = false) AnomalyType type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            Pageable pageable) {
        return ResponseEntity
                .ok(alertService.getFilteredAlerts(status, pipelineId, type, startDate, endDate, pageable));
    }

    @GetMapping("/{id}")
    public ResponseEntity<AlertDTO> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(alertService.getById(id));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<Void> updateStatus(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateAlertStatusRequest body) {
        UUID tenantId = TenantContext.getTenantId();
        alertService.updateStatus(id, tenantId, body.status());
        return ResponseEntity.noContent().build();
    }
}
