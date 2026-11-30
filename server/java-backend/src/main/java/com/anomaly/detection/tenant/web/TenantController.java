package com.anomaly.detection.tenant.web;

import com.anomaly.detection.tenant.dto.BulkCreateTenantsRequest;
import com.anomaly.detection.tenant.dto.BulkCreateTenantsResponse;
import com.anomaly.detection.tenant.dto.CreateTenantRequest;
import com.anomaly.detection.tenant.dto.TenantResponseDTO;
import com.anomaly.detection.tenant.dto.UpdateTenantRequest;
import com.anomaly.detection.tenant.service.TenantService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import java.util.UUID;

@RestController
@RequestMapping("/admin/tenants")
public class TenantController {

    private final TenantService tenantService;

    public TenantController(TenantService tenantService) {
        this.tenantService = tenantService;
    }

    @PostMapping
    public ResponseEntity<TenantResponseDTO> create(@Valid @RequestBody CreateTenantRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(tenantService.create(request));
    }

    // Auto-create platform tenants from a connector's tenant JSON (idempotent: existing usernames
    // are reused, not duplicated). Lets the wizard's JSON import go create → link → activate without
    // a manual Tenants-view step.
    @PostMapping("/bulk")
    public ResponseEntity<BulkCreateTenantsResponse> createBulk(@RequestBody BulkCreateTenantsRequest request) {
        return ResponseEntity.ok(tenantService.createBulk(request));
    }

    @GetMapping
    public ResponseEntity<Page<TenantResponseDTO>> getAll(
            @PageableDefault(size = 20) Pageable pageable,
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false, defaultValue = "false") boolean includeSystem) {
        Page<TenantResponseDTO> result = tenantService.getAllResponse(pageable, includeSystem);
        return ResponseEntity.ok(result);
    }

    @GetMapping("/{id}")
    public ResponseEntity<TenantResponseDTO> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(tenantService.getByIdResponse(id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<TenantResponseDTO> update(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateTenantRequest request) {
        return ResponseEntity.ok(tenantService.update(id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        tenantService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
