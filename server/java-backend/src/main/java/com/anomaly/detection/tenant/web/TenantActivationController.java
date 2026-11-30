package com.anomaly.detection.tenant.web;

import com.anomaly.detection.tenant.dto.TenantActivationJobDTO;
import com.anomaly.detection.tenant.service.TenantActivationService;
import com.anomaly.detection.tenant.service.TenantActivationStatusService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/admin/tenant-activations")
@PreAuthorize("hasAuthority('ADMIN')")
public class TenantActivationController {

    private final TenantActivationService activationService;
    private final TenantActivationStatusService activationStatusService;

    public TenantActivationController(TenantActivationService activationService,
                                      TenantActivationStatusService activationStatusService) {
        this.activationService = activationService;
        this.activationStatusService = activationStatusService;
    }

    @GetMapping("/{id}")
    public ResponseEntity<TenantActivationJobDTO> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(activationStatusService.getJob(id));
    }

    @PostMapping("/{id}/retry")
    public ResponseEntity<Void> retryFailed(@PathVariable UUID id) {
        activationStatusService.retryFailed(id);
        return ResponseEntity.accepted().build();
    }

    record BulkActivationRequest(UUID connectorId, List<String> externalIds) {}

    @PostMapping("/bulk")
    public ResponseEntity<Map<String, Object>> bulkActivate(@RequestBody BulkActivationRequest request) {
        return ResponseEntity.accepted().body(
                activationService.bulkActivate(request.connectorId(), request.externalIds()));
    }

    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> connectorStatus(@RequestParam UUID connectorId) {
        return ResponseEntity.ok(activationStatusService.connectorActivationStatus(connectorId));
    }
}
