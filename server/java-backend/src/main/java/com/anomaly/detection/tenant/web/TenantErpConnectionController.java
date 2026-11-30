package com.anomaly.detection.tenant.web;

import com.anomaly.detection.config.TenantContext;
import com.anomaly.detection.tenant.dto.TenantErpConnectionDTO;
import com.anomaly.detection.tenant.service.AdminTenantErpConnectionService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/tenant/erp-connections")
public class TenantErpConnectionController {

    private final AdminTenantErpConnectionService service;

    public TenantErpConnectionController(AdminTenantErpConnectionService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<List<TenantErpConnectionDTO>> getMyConnections() {
        UUID tenantId = TenantContext.getTenantId();
        return ResponseEntity.ok(service.getAllForTenant(tenantId));
    }
}
