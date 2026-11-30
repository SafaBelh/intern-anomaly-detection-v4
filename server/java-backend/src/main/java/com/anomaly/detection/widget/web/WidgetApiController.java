package com.anomaly.detection.widget.web;

import com.anomaly.detection.config.TenantContext;
import com.anomaly.detection.alert.dto.AlertDTO;
import com.anomaly.detection.series.dto.AnomalyDTO;
import com.anomaly.detection.feedback.dto.FeedbackDTO;
import com.anomaly.detection.document.dto.DocumentDTO;
import com.anomaly.detection.series.dto.SeriesAnalysisDTO;
import com.anomaly.detection.dashboard.dto.StatsDTO;
import com.anomaly.detection.engine.python.DetectResponse;
import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.tenant.entity.TenantErpConnection;
import com.anomaly.detection.alert.enums.AlertStatus;
import com.anomaly.detection.series.enums.AnomalyType;
import com.anomaly.detection.pipeline.enums.PipelineKind;
import com.anomaly.detection.pipeline.enums.PipelineStatus;
import com.anomaly.detection.series.enums.Severity;
import com.anomaly.detection.pipeline.repository.PipelineRepository;
import com.anomaly.detection.tenant.repository.TenantErpConnectionRepository;
import com.anomaly.detection.security.WidgetTokenService;
import com.anomaly.detection.security.WidgetTokenService.WidgetAuth;
import com.anomaly.detection.dashboard.service.AdminService;
import com.anomaly.detection.alert.service.AlertService;
import com.anomaly.detection.series.service.AnomalyQueryService;
import com.anomaly.detection.connector.service.ErpConnectorService;
import com.anomaly.detection.feedback.service.FeedbackService;
import com.anomaly.detection.pipeline.service.PipelineService;
import com.anomaly.detection.series.service.SeriesAnalysisService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

@RestController
@RequestMapping("/widgets")
public class WidgetApiController {

    private static final String SCOPE_ANOMALIES_READ = "anomalies:read";
    private static final String WIDGET_ID_ALERTS = "anomaly-alerts";
    private static final String WIDGET_ID_ANOMALIES = "anomaly-anomalies";

    private static final Set<String> DISABLED_WIDGET_STATUSES = Set.of("paused", "disabled", "inactive");

    private final WidgetTokenService widgetTokenService;
    private final AlertService alertService;
    private final FeedbackService feedbackService;
    private final TenantErpConnectionRepository tenantConnRepo;
    private final AnomalyQueryService anomalyQueryService;
    private final PipelineService pipelineService;
    private final PipelineRepository pipelineRepository;
    private final SeriesAnalysisService seriesAnalysisService;
    private final ErpConnectorService erpConnectorService;
    private final AdminService adminService;

    public WidgetApiController(WidgetTokenService widgetTokenService, AlertService alertService,
                               FeedbackService feedbackService, TenantErpConnectionRepository tenantConnRepo,
                               AnomalyQueryService anomalyQueryService, PipelineService pipelineService,
                               PipelineRepository pipelineRepository, SeriesAnalysisService seriesAnalysisService,
                               ErpConnectorService erpConnectorService, AdminService adminService) {
        this.widgetTokenService = widgetTokenService;
        this.alertService = alertService;
        this.feedbackService = feedbackService;
        this.tenantConnRepo = tenantConnRepo;
        this.anomalyQueryService = anomalyQueryService;
        this.pipelineService = pipelineService;
        this.pipelineRepository = pipelineRepository;
        this.seriesAnalysisService = seriesAnalysisService;
        this.erpConnectorService = erpConnectorService;
        this.adminService = adminService;
    }

    private WidgetAuth authorize(String authorizationHeader, String scope) {
        return authorize(authorizationHeader, scope, null);
    }

    private WidgetAuth authorize(String authorizationHeader, String scope, String widgetType) {
        WidgetAuth auth = widgetTokenService.verify(authorizationHeader);
        widgetTokenService.requireScope(auth, scope);
        requireWidgetEnabled(auth.connectorId(), widgetType);
        enterScope(auth.connectorId(), auth.externalId());
        return auth;
    }

    private void requireWidgetEnabled(UUID connectorId, String widgetType) {
        if (widgetType == null || widgetType.isBlank()) return;
        Map<String, Object> config = erpConnectorService.getWidgetConfig(connectorId);
        Object entry = config.get(widgetType);
        if (isDisabledWidgetEntry(entry)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Widget is disabled for this connector: " + widgetType);
        }
    }

    private boolean isDisabledWidgetEntry(Object entry) {
        if (entry instanceof Boolean enabled) return Boolean.FALSE.equals(enabled);
        if (!(entry instanceof Map<?, ?> map)) return false;
        Object enabled = map.get("enabled");
        if (Boolean.FALSE.equals(enabled)) return true;
        Object status = map.get("status");
        return status != null && DISABLED_WIDGET_STATUSES.contains(String.valueOf(status).trim().toLowerCase());
    }

    // Tenant isolation boundary. The token's externalId is the ONLY tenant discriminator: two
    // tenants of the same ERP present the same issuer/public key but different externalId claims,
    // so each resolves to its own platform tenant here. We require an ACTIVE (connectorId,
    // externalId) link — a token whose tenant was never linked, or was deactivated, resolves to
    // nothing and is rejected. Every downstream query is then scoped to TenantContext.getTenantId()
    // (and by-id lookups use findByIdAndTenantId), so one tenant can never read another's data.
    // We clear first so a pooled request thread starts from a clean slate (no residual scope).
    private void enterScope(UUID connectorId, String externalId) {
        TenantContext.clear();
        UUID tenantId = tenantConnRepo.findByConnectorIdAndExternalId(connectorId, externalId)
                .filter(link -> Boolean.TRUE.equals(link.getActive()))
                .map(TenantErpConnection::getTenantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "No active tenant link for this ERP token"));
        TenantContext.setTenantId(tenantId);
        TenantContext.setConnectorId(connectorId);
        TenantContext.setExternalId(externalId);
        TenantContext.setIsErpSession(true);
    }

    private <T> ResponseEntity<T> withAuthorizedScope(String authorizationHeader, String scope, Function<WidgetAuth, T> action) {
        WidgetAuth auth = authorize(authorizationHeader, scope);
        try {
            return ResponseEntity.ok(action.apply(auth));
        } finally {
            TenantContext.clear();
        }
    }

    private <T> ResponseEntity<T> withAuthorizedWidget(String authorizationHeader, String scope, String widgetType, Function<WidgetAuth, T> action) {
        WidgetAuth auth = authorize(authorizationHeader, scope, widgetType);
        try {
            return ResponseEntity.ok(action.apply(auth));
        } finally {
            TenantContext.clear();
        }
    }

    @GetMapping("/alerts")
    public ResponseEntity<Page<AlertDTO>> alerts(
            @RequestHeader(value = "Authorization", required = false) String authz,
            @RequestParam(required = false, defaultValue = "PENDING") AlertStatus status,
            @RequestParam(required = false) AnomalyType type,
            Pageable pageable) {
        return withAuthorizedWidget(authz, "alerts:read", WIDGET_ID_ALERTS,
                auth -> alertService.getFilteredAlerts(status, null, type, null, null, pageable));
    }

    @GetMapping("/alerts/{id}")
    public ResponseEntity<AlertDTO> alert(
            @RequestHeader(value = "Authorization", required = false) String authz,
            @PathVariable UUID id) {
        return withAuthorizedWidget(authz, "alerts:read", WIDGET_ID_ALERTS, auth -> alertService.getById(id));
    }

    @PostMapping("/feedback/{alertId}")
    public ResponseEntity<FeedbackDTO> feedback(
            @RequestHeader(value = "Authorization", required = false) String authz,
            @PathVariable UUID alertId,
            @RequestBody FeedbackBody body) {
        return withAuthorizedWidget(authz, "alerts:feedback", WIDGET_ID_ALERTS,
                auth -> feedbackService.process(alertId, body.decision(), body.comment()));
    }

    @GetMapping("/anomalies")
    public ResponseEntity<Page<AnomalyDTO>> anomalies(
            @RequestHeader(value = "Authorization", required = false) String authz,
            @RequestParam(required = false) AnomalyType type,
            @RequestParam(required = false) Severity severity,
            Pageable pageable) {
        return withAuthorizedWidget(authz, SCOPE_ANOMALIES_READ, WIDGET_ID_ANOMALIES,
                auth -> anomalyQueryService.getAnomalies(type, severity, pageable));
    }

    @GetMapping("/anomalies/aggregate")
    public ResponseEntity<Map<String, Object>> anomaliesAggregate(
            @RequestHeader(value = "Authorization", required = false) String authz,
            @RequestParam(required = false) AnomalyType type,
            @RequestParam(required = false) Severity severity) {
        return withAuthorizedWidget(authz, SCOPE_ANOMALIES_READ, WIDGET_ID_ANOMALIES,
                auth -> anomalyQueryService.getAggregate(type, severity));
    }

    @GetMapping("/anomalies/{id}")
    public ResponseEntity<AnomalyDTO> anomaly(
            @RequestHeader(value = "Authorization", required = false) String authz,
            @PathVariable UUID id) {
        return withAuthorizedWidget(authz, SCOPE_ANOMALIES_READ, WIDGET_ID_ANOMALIES, auth -> anomalyQueryService.getById(id));
    }

    @GetMapping("/anomalies/{id}/distribution")
    public ResponseEntity<Map<String, Object>> anomalyDistribution(
            @RequestHeader(value = "Authorization", required = false) String authz,
            @PathVariable UUID id) {
        return withAuthorizedWidget(authz, SCOPE_ANOMALIES_READ, WIDGET_ID_ANOMALIES, auth -> anomalyQueryService.getDistribution(id));
    }

    @PostMapping("/anomalies/{anomalyId}/feedback")
    public ResponseEntity<FeedbackDTO> anomalyFeedback(
            @RequestHeader(value = "Authorization", required = false) String authz,
            @PathVariable UUID anomalyId,
            @RequestBody FeedbackBody body) {
        return withAuthorizedWidget(authz, "alerts:feedback", WIDGET_ID_ANOMALIES,
                auth -> feedbackService.processAnomaly(anomalyId, body.decision(), body.comment()));
    }

    // Invoice-only: widgets score factures. Orders are not exposed to external ERPs.
    @PostMapping("/score-check")
    public ResponseEntity<DetectResponse> scoreCheck(
            @RequestHeader(value = "Authorization", required = false) String authz,
            @RequestBody DocumentDTO dto) {
        return withAuthorizedWidget(authz, "score:read", "anomaly-score", auth -> {
            Pipeline pipeline = resolvePipelineOfKind(TenantContext.getTenantId(), auth.connectorId(), auth.externalId(), PipelineKind.FACTURE);
            if (pipeline == null)
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No invoice pipeline for this tenant");
            return pipelineService.checkDocument(pipeline.getId(), dto);
        });
    }

    // Tells the external ERP exactly which fields to submit to /score-check for THIS tenant:
    // amount, date, optional status, then one field per grouping dimension (from the pipeline config).
    @GetMapping("/score-check/schema")
    public ResponseEntity<List<Map<String, Object>>> scoreCheckSchema(
            @RequestHeader(value = "Authorization", required = false) String authz) {
        return withAuthorizedWidget(authz, "score:read", "anomaly-score", auth -> {
            Pipeline pipeline = resolvePipelineOfKind(TenantContext.getTenantId(), auth.connectorId(), auth.externalId(), PipelineKind.FACTURE);
            if (pipeline == null)
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No invoice pipeline for this tenant");
            return pipelineService.scoreCheckSchema(pipeline.getId());
        });
    }

    @GetMapping("/budget/analysis")
    public ResponseEntity<Map<String, Object>> budgetAnalysis(
            @RequestHeader(value = "Authorization", required = false) String authz,
            @RequestParam(required = false) String targetDate) {
        return withAuthorizedScope(authz, "budget:read",
                auth -> erpConnectorService.budgetAnalysisForTenant(
                        TenantContext.getTenantId(), parseDate(targetDate), auth.connectorId()));
    }

    @GetMapping("/budget/series-analysis")
    public ResponseEntity<List<SeriesAnalysisDTO>> budgetSeriesAnalysis(
            @RequestHeader(value = "Authorization", required = false) String authz,
            @RequestParam(defaultValue = "FACTURE") PipelineKind pipelineType,
            @RequestParam(required = false) Integer year) {
        return withAuthorizedScope(authz, "budget:read",
                auth -> seriesAnalysisService.analyse(pipelineType, year));
    }

    @GetMapping("/stats")
    public ResponseEntity<StatsDTO> stats(
            @RequestHeader(value = "Authorization", required = false) String authz) {
        return withAuthorizedScope(authz, "stats:read",
                auth -> adminService.getStatsForTenant(TenantContext.getTenantId()));
    }

    private Pipeline resolvePipelineOfKind(UUID tenantId, UUID connectorId, String externalId, PipelineKind kind) {
        Pipeline match = null;
        for (Pipeline p : pipelineRepository.findAllByTenantId(tenantId)) {
            if (p.getKind() != kind
                    || (externalId != null && p.getExternalId() != null && !externalId.equals(p.getExternalId()))
                    || (connectorId != null && p.getConnectorId() != null && !connectorId.equals(p.getConnectorId()))) {
                continue;
            }
            if (match == null || p.getStatus() == PipelineStatus.ACTIVE) match = p;
        }
        return match;
    }

    private static LocalDate parseDate(String s) {
        try {
            return s == null || s.isBlank() ? null : LocalDate.parse(s);
        } catch (Exception _) {
            return null;
        }
    }

    public record FeedbackBody(AlertStatus decision, String comment) {}
}
