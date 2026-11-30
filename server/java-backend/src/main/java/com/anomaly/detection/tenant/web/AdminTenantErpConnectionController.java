package com.anomaly.detection.tenant.web;

import com.anomaly.detection.tenant.dto.BulkTenantErpConnectionRequest;
import com.anomaly.detection.tenant.dto.BulkTenantErpConnectionResponse;
import com.anomaly.detection.tenant.dto.TenantActivationJobDTO;
import com.anomaly.detection.tenant.dto.TenantErpConnectionDTO;
import com.anomaly.detection.tenant.service.AdminTenantErpConnectionService;
import com.anomaly.detection.tenant.service.TenantActivationService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/admin/tenant-connections")
@PreAuthorize("hasAuthority('ADMIN')")
public class AdminTenantErpConnectionController {

    private static final String ACTIVE_FIELD = "active";

    private final AdminTenantErpConnectionService service;
    private final TenantActivationService tenantActivationService;

    public AdminTenantErpConnectionController(AdminTenantErpConnectionService service,
                                               TenantActivationService tenantActivationService) {
        this.service = service;
        this.tenantActivationService = tenantActivationService;
    }

    @PostMapping
    public ResponseEntity<TenantErpConnectionDTO> create(@RequestBody Map<String, Object> body) {
        UUID tenantId = UUID.fromString((String) body.get("tenantId"));
        UUID connectorId = UUID.fromString((String) body.get("connectorId"));
        String externalId = (String) body.get("externalId");
        String notes = (String) body.get("notes");
        String tenantExternalLabel = (String) body.get("tenantExternalLabel");
        String processedTemplatesJson = (String) body.get("processedTemplatesJson");
        Boolean active = (Boolean) body.get(ACTIVE_FIELD);
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(
            tenantId, connectorId, externalId, tenantExternalLabel, notes, processedTemplatesJson, active));
    }

    @PostMapping("/bulk")
    public ResponseEntity<BulkTenantErpConnectionResponse> createBulk(@RequestBody BulkTenantErpConnectionRequest request) {
        BulkTenantErpConnectionResponse response = service.createBulk(request);
        if (response.getTotalFailed() > 0) {
            return ResponseEntity.status(HttpStatus.MULTI_STATUS).body(response);
        }

        return response.getTotalCreated() > 0
            ? ResponseEntity.status(HttpStatus.CREATED).body(response)
            : ResponseEntity.ok(response);
    }

    @GetMapping
    public ResponseEntity<List<TenantErpConnectionDTO>> getAll(
            @RequestParam(required = false) UUID tenantId,
            @RequestParam(required = false) UUID connectorId) {
        return ResponseEntity.ok(service.getAll(tenantId, connectorId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<TenantErpConnectionDTO> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(service.getById(id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<TenantErpConnectionDTO> update(
            @PathVariable UUID id,
            @RequestBody Map<String, Object> body) {
        Boolean active = body.containsKey(ACTIVE_FIELD) ? (Boolean) body.get(ACTIVE_FIELD) : null;
        String notes = (String) body.get("notes");
        String externalId = (String) body.get("externalId");
        String tenantExternalLabel = (String) body.get("tenantExternalLabel");
        String processedTemplatesJson = (String) body.get("processedTemplatesJson");
        return ResponseEntity.ok(service.update(id, active, notes, externalId, tenantExternalLabel, processedTemplatesJson));
    }

    @GetMapping("/{id}/source-connection")
    public ResponseEntity<com.anomaly.detection.tenant.dto.TenantSourceConnectionDTO> getSourceConnection(
            @PathVariable UUID id) {
        return ResponseEntity.ok(service.getSourceConnection(id));
    }

    @PutMapping("/{id}/source-connection")
    public ResponseEntity<com.anomaly.detection.tenant.dto.TenantSourceConnectionDTO> updateSourceConnection(
            @PathVariable UUID id,
            @RequestBody com.anomaly.detection.tenant.dto.TenantSourceConnectionDTO dto) {
        return ResponseEntity.ok(service.updateSourceConnection(id, dto));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/activate")
    public ResponseEntity<TenantActivationJobDTO> activateConnection(@PathVariable UUID id) {
        TenantErpConnectionDTO conn = service.getById(id);
        if (!Boolean.TRUE.equals(conn.getActive())) {
            throw new IllegalStateException("Connection must be active before activation");
        }
        TenantActivationJobDTO job = tenantActivationService.createActivationJob(
            conn.getTenantId(), conn.getConnectorId(), conn.getExternalId());
        service.markActivationStarted(id, job.getId());
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(job);
    }
}
