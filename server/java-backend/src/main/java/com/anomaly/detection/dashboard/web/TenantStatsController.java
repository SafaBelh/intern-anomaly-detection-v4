package com.anomaly.detection.dashboard.web;

import com.anomaly.detection.config.TenantContext;
import com.anomaly.detection.dashboard.dto.StatsDTO;
import com.anomaly.detection.tenant.dto.TenantChartsDTO;
import com.anomaly.detection.dashboard.service.AdminService;
import com.anomaly.detection.dashboard.service.TenantDashboardService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/stats")
public class TenantStatsController {

    private final AdminService adminService;
    private final TenantDashboardService tenantDashboardService;

    public TenantStatsController(AdminService adminService, TenantDashboardService tenantDashboardService) {
        this.adminService = adminService;
        this.tenantDashboardService = tenantDashboardService;
    }

    @GetMapping
    public ResponseEntity<StatsDTO> getMyStats() {
        UUID tenantId = TenantContext.getTenantId();
        return ResponseEntity.ok(adminService.getStatsForTenant(tenantId));
    }

    @GetMapping("/charts")
    public ResponseEntity<TenantChartsDTO> getMyCharts() {
        UUID tenantId = TenantContext.getTenantId();
        return ResponseEntity.ok(tenantDashboardService.charts(tenantId));
    }
}
