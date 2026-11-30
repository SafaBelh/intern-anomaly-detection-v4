package com.anomaly.detection.dashboard.web;

import com.anomaly.detection.dashboard.dto.StatsDTO;
import com.anomaly.detection.alert.enums.AlertStatus;
import com.anomaly.detection.pipeline.enums.PipelineRunStatus;
import com.anomaly.detection.pipeline.enums.PipelineStatus;
import com.anomaly.detection.auth.enums.Role;
import com.anomaly.detection.alert.repository.AlertRepository;
import com.anomaly.detection.series.repository.AnomalyRepository;
import com.anomaly.detection.connector.repository.ErpConnectorRepository;
import com.anomaly.detection.document.repository.DocumentRepository;
import com.anomaly.detection.pipeline.repository.PipelineRepository;
import com.anomaly.detection.pipeline.repository.PipelineRunRepository;
import com.anomaly.detection.series.repository.SeriesRepository;
import com.anomaly.detection.tenant.repository.TenantRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.anomaly.detection.dashboard.service.AdminService;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/admin/stats")
@PreAuthorize("hasAuthority('ADMIN')")
public class AdminStatsController {

    private final TenantRepository tenantRepository;
    private final PipelineRepository pipelineRepository;
    private final PipelineRunRepository pipelineRunRepository;
    private final AlertRepository alertRepository;
    private final DocumentRepository documentRepository;
    private final AnomalyRepository anomalyRepository;
    private final SeriesRepository seriesRepository;
    private final ErpConnectorRepository erpConnectorRepository;
    private final AdminService adminService;

    public AdminStatsController(TenantRepository tenantRepository,
                                PipelineRepository pipelineRepository,
                                PipelineRunRepository pipelineRunRepository,
                                AlertRepository alertRepository,
                                DocumentRepository documentRepository,
                                AnomalyRepository anomalyRepository,
                                SeriesRepository seriesRepository,
                                ErpConnectorRepository erpConnectorRepository,
                                AdminService adminService) {
        this.tenantRepository = tenantRepository;
        this.pipelineRepository = pipelineRepository;
        this.pipelineRunRepository = pipelineRunRepository;
        this.alertRepository = alertRepository;
        this.documentRepository = documentRepository;
        this.anomalyRepository = anomalyRepository;
        this.seriesRepository = seriesRepository;
        this.erpConnectorRepository = erpConnectorRepository;
        this.adminService = adminService;
    }

    @GetMapping
    public ResponseEntity<StatsDTO> getStats() {
        StatsDTO stats = new StatsDTO();

        stats.setTenantsCount(tenantRepository.countByRoleNot(Role.ADMIN));
        stats.setTotalPipelinesCount(pipelineRepository.count());
        stats.setActivePipelinesCount(pipelineRepository.countByStatus(PipelineStatus.ACTIVE));

        Instant sevenDaysAgo = Instant.now().minus(7, ChronoUnit.DAYS);
        stats.setExecutionsLast7Days(pipelineRunRepository.countByStartedAtAfter(sevenDaysAgo));
        stats.setFailedRunsLast7Days(
                pipelineRunRepository.countByStatusAndStartedAtAfter(PipelineRunStatus.FAILED, sevenDaysAgo));
        stats.setSuccessfulRunsLast7Days(
                pipelineRunRepository.countByStatusAndStartedAtAfter(PipelineRunStatus.SUCCESS, sevenDaysAgo));

        stats.setDocumentsCount(documentRepository.count());
        stats.setAnomaliesCount(anomalyRepository.count());
        stats.setTotalSeries(seriesRepository.count());
        stats.setTotalDocumentAmount(documentRepository.sumAllAmount());
        stats.setAnomalyDocumentAmount(documentRepository.sumAnomalyAmount());

        stats.setMonthlyTrend(StatsDTO.lastTwelve(documentRepository.monthlyTrendAllTenants().stream()
                .map(StatsDTO::toMonthBucket).toList()));
        stats.setAnomaliesByType(anomalyRepository.countAllGroupedByType().stream()
                .map(StatsDTO::toTypeCount).toList());

        stats.setTotalConnectors(erpConnectorRepository.count());

        Map<String, Long> alertsByStatus = new LinkedHashMap<>();
        for (Object[] row : alertRepository.countByStatusGrouped()) {
            AlertStatus status = (AlertStatus) row[0];
            Long count = (Long) row[1];
            alertsByStatus.put(status.name(), count);
        }
        stats.setAlertsByStatus(alertsByStatus);

        return ResponseEntity.ok(stats);
    }

    @GetMapping("/tenant/{tenantId}")
    public ResponseEntity<StatsDTO> getStatsByTenant(@PathVariable UUID tenantId) {
        return ResponseEntity.ok(adminService.getStatsForTenant(tenantId));
    }
}
