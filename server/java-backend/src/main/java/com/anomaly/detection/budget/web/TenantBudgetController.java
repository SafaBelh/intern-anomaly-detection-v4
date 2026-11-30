package com.anomaly.detection.budget.web;

import com.anomaly.detection.config.TenantContext;
import com.anomaly.detection.series.dto.SeriesAnalysisDTO;
import com.anomaly.detection.budget.dto.BudgetTemplateDTO;
import com.anomaly.detection.pipeline.enums.PipelineKind;
import com.anomaly.detection.connector.service.ErpConnectorService;
import com.anomaly.detection.series.service.SeriesAnalysisService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/budget")
public class TenantBudgetController {

    private static final String NO_TENANT_IN_CONTEXT_MESSAGE = "Aucun tenant dans le contexte";
    private static final String KEY_ERROR = "error";
    private static final String KEY_MESSAGE = "message";
    private static final String KEY_STATUS = "status";

    private final ErpConnectorService erpConnectorService;
    private final SeriesAnalysisService seriesAnalysisService;

    public TenantBudgetController(ErpConnectorService erpConnectorService,
                                  SeriesAnalysisService seriesAnalysisService) {
        this.erpConnectorService = erpConnectorService;
        this.seriesAnalysisService = seriesAnalysisService;
    }

    @GetMapping("/series-analysis")
    public ResponseEntity<List<SeriesAnalysisDTO>> seriesAnalysis(
            @RequestParam(name = "pipelineType", defaultValue = "FACTURE") String pipelineType,
            @RequestParam(required = false) Integer year) {
        if (TenantContext.getTenantId() == null) return ResponseEntity.ok(List.of());
        return ResponseEntity.ok(seriesAnalysisService.analyse(parseKind(pipelineType), year));
    }

    @org.springframework.web.bind.annotation.PostMapping("/manual-analysis")
    public ResponseEntity<List<SeriesAnalysisDTO>> manualAnalysis(
            @RequestParam(name = "pipelineType", defaultValue = "FACTURE") String pipelineType,
            @RequestParam(required = false) Integer year,
            @org.springframework.web.bind.annotation.RequestBody(required = false) Map<String, Double> budgets) {
        if (TenantContext.getTenantId() == null) return ResponseEntity.ok(List.of());
        return ResponseEntity.ok(seriesAnalysisService.analyseManual(parseKind(pipelineType), year, budgets));
    }

    private PipelineKind parseKind(String pipelineType) {
        try { return PipelineKind.valueOf(pipelineType.toUpperCase()); }
        catch (Exception _) { return PipelineKind.FACTURE; }
    }

    @GetMapping("/connectors")
    public ResponseEntity<Map<String, Object>> connectors() {
        UUID tenantId = TenantContext.getTenantId();
        if (tenantId == null) {
            return ResponseEntity.ok(Map.of(KEY_STATUS, KEY_ERROR, KEY_MESSAGE, NO_TENANT_IN_CONTEXT_MESSAGE));
        }
        return ResponseEntity.ok(erpConnectorService.budgetConnectorsForTenant(tenantId));
    }

    @GetMapping("/analysis")
    public ResponseEntity<Map<String, Object>> analysis(@RequestParam(required = false) String targetDate,
            @RequestParam(required = false) UUID connectorId) {
        UUID tenantId = TenantContext.getTenantId();
        if (tenantId == null) {
            return ResponseEntity.ok(Map.of(KEY_STATUS, KEY_ERROR, KEY_MESSAGE, NO_TENANT_IN_CONTEXT_MESSAGE));
        }
        return ResponseEntity.ok(erpConnectorService.budgetAnalysisForTenant(tenantId, parseDate(targetDate), connectorId));
    }

    @GetMapping("/template")
    public ResponseEntity<BudgetTemplateDTO> tenantBudgetTemplate(@RequestParam(required = false) UUID connectorId) {
        UUID tenantId = TenantContext.getTenantId();
        if (tenantId == null) return ResponseEntity.ok(new BudgetTemplateDTO());
        return ResponseEntity.ok(erpConnectorService.tenantBudgetTemplate(tenantId, connectorId));
    }

    @org.springframework.web.bind.annotation.PutMapping("/template")
    public ResponseEntity<BudgetTemplateDTO> saveTenantBudgetTemplate(
            @RequestParam(required = false) UUID connectorId,
            @org.springframework.web.bind.annotation.RequestBody BudgetTemplateDTO template) {
        UUID tenantId = TenantContext.getTenantId();
        if (tenantId == null) return ResponseEntity.status(401).build();
        return ResponseEntity.ok(erpConnectorService.saveTenantBudgetTemplate(tenantId, connectorId, template));
    }

    private java.time.LocalDate parseDate(String targetDate) {
        try {
            return targetDate == null || targetDate.isBlank() ? null : java.time.LocalDate.parse(targetDate);
        } catch (Exception _) {
            return null;
        }
    }
}
