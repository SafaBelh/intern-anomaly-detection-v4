package com.anomaly.detection.connector.web;

import com.anomaly.detection.connector.dto.ErpConnectorDTO;
import com.anomaly.detection.budget.dto.BudgetTemplateDTO;
import com.anomaly.detection.engine.adapter.DataSourceAdapter;
import com.anomaly.detection.connector.service.ConnectorCsvSourceService;
import com.anomaly.detection.connector.service.ErpConnectorService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/admin/connectors")
@PreAuthorize("hasAuthority('ADMIN')")
public class ErpConnectorController {

    private final ErpConnectorService service;
    private final ConnectorCsvSourceService csvSourceService;
    private final com.anomaly.detection.connector.service.SeriesProfilerService seriesProfilerService;

    public ErpConnectorController(ErpConnectorService service,
                                  ConnectorCsvSourceService csvSourceService,
                                  com.anomaly.detection.connector.service.SeriesProfilerService seriesProfilerService) {
        this.service = service;
        this.csvSourceService = csvSourceService;
        this.seriesProfilerService = seriesProfilerService;
    }

    @PostMapping
    public ResponseEntity<ErpConnectorDTO> create(@Valid @RequestBody ErpConnectorDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(dto));
    }

    @PostMapping(value = "/{id}/csv-source", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, Object>> uploadCsvSource(
            @PathVariable UUID id,
            @RequestParam("table") String table,
            @RequestPart("file") MultipartFile file) throws Exception {
        DataSourceAdapter.PreviewResult result = csvSourceService.uploadCsvSource(id, table, file);
        return ResponseEntity.ok(Map.of(
                "columns", result.columns(),
                "sample",  result.sampleRows()
        ));
    }

    @PostMapping("/preview-connection")
    public ResponseEntity<Map<String, Object>> previewConnectionUnsaved(@RequestBody ErpConnectorDTO dto) {
        return ResponseEntity.ok(service.testConnection(dto));
    }

    @PostMapping("/schema")
    public ResponseEntity<Map<String, Object>> getSchemaUnsaved(@RequestBody ErpConnectorDTO dto) {
        return ResponseEntity.ok(service.discoverSchema(dto));
    }

    // Phase 1 of lazy discovery: table names only (cheap on large sources). Drives the
    // wizard's table-selection checklist without describing every table's columns.
    @PostMapping("/tables")
    public ResponseEntity<Map<String, Object>> listTablesUnsaved(@RequestBody ErpConnectorDTO dto) {
        return ResponseEntity.ok(service.listTables(dto));
    }

    // Phase 2: describe only the tables the user selected (columns + relations).
    @PostMapping("/describe")
    public ResponseEntity<Map<String, Object>> describeTablesUnsaved(@RequestBody DescribeTablesRequest request) {
        return ResponseEntity.ok(service.describeTables(request.connector(), request.tables()));
    }

    public record DescribeTablesRequest(ErpConnectorDTO connector, java.util.List<String> tables) {}

    @PostMapping("/preview-table")
    public ResponseEntity<Map<String, Object>> previewTableUnsaved(
            @RequestParam String table,
            @RequestParam(defaultValue = "10") int limit,
            @RequestBody ErpConnectorDTO dto) {
        return ResponseEntity.ok(service.previewTable(dto, table, limit));
    }

    @PostMapping("/adapter-preview")
    public ResponseEntity<Map<String, Object>> adapterPreviewUnsaved(
            @RequestBody AdapterPreviewRequest request) {
        return ResponseEntity.ok(service.previewAdapterSql(
                request.connector(), request.sql(),
                request.limit() != null ? request.limit() : 50, request.csvTables()));
    }

    @PostMapping("/adapter-distinct")
    public ResponseEntity<Map<String, Object>> adapterDistinctUnsaved(
            @RequestBody AdapterPreviewRequest request) {
        return ResponseEntity.ok(service.adapterDistinctValues(
                request.connector(), request.sql(), request.column(), request.csvTables()));
    }

    public record AdapterPreviewRequest(ErpConnectorDTO connector, String sql, String column, Integer limit,
            java.util.Map<String, java.util.List<java.util.Map<String, String>>> csvTables) {}

    @PostMapping("/profile-grouping")
    public ResponseEntity<Map<String, Object>> profileGrouping(@RequestBody ProfileGroupingRequest request) {
        com.anomaly.detection.connector.service.SeriesProfilerService.ProfileRequest profileRequest =
                new com.anomaly.detection.connector.service.SeriesProfilerService.ProfileRequest()
                        .connector(request.connector())
                        .sql(request.sql())
                        .dateColumn(request.dateColumn())
                        .amountColumn(request.amountColumn())
                        .dimensions(request.dimensions())
                        .tenantColumn(request.tenantColumn())
                        .externalTenantId(request.externalTenantId())
                        .focusCombo(request.combo())
                        .maxRows(request.maxRows())
                        .lookbackYears(request.lookbackYears());
        return ResponseEntity.ok(seriesProfilerService.profile(profileRequest));
    }

    public record ProfileGroupingRequest(ErpConnectorDTO connector, String sql, String dateColumn,
                                         String amountColumn, java.util.List<Map<String, String>> dimensions,
                                         String tenantColumn, String externalTenantId,
                                         java.util.List<String> combo, Integer maxRows, Integer lookbackYears) {}

    @PostMapping("/{id}/duplicate")
    public ResponseEntity<ErpConnectorDTO> duplicate(@PathVariable UUID id,
                                                     @RequestBody DuplicateConnectorRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.duplicate(
                id, request.name(), request.jdbcUrl(), request.jdbcUsername(), request.jdbcPassword()));
    }

    public record DuplicateConnectorRequest(String name, String jdbcUrl, String jdbcUsername, String jdbcPassword) {}

    @PostMapping("/{id}/sync-family")
    public ResponseEntity<Map<String, Object>> syncFamily(@PathVariable UUID id) {
        return ResponseEntity.ok(service.syncFamily(id));
    }

    @GetMapping
    public ResponseEntity<Page<ErpConnectorDTO>> getAll(@PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(service.getAll(pageable));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ErpConnectorDTO> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(service.getById(id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ErpConnectorDTO> update(@PathVariable UUID id, @Valid @RequestBody ErpConnectorDTO dto) {
        return ResponseEntity.ok(service.update(id, dto));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/preview-connection")
    public ResponseEntity<Map<String, Object>> previewConnection(@PathVariable UUID id) {
        return ResponseEntity.ok(service.testConnection(id));
    }

    @GetMapping("/{id}/schema")
    public ResponseEntity<Map<String, Object>> getSchema(@PathVariable UUID id) {
        return ResponseEntity.ok(service.discoverSchema(id));
    }

    @GetMapping("/{id}/tables")
    public ResponseEntity<Map<String, Object>> listTables(@PathVariable UUID id) {
        return ResponseEntity.ok(service.listTables(id));
    }

    @PostMapping("/{id}/describe")
    public ResponseEntity<Map<String, Object>> describeTables(@PathVariable UUID id,
            @RequestBody DescribeTablesRequest request) {
        return ResponseEntity.ok(service.describeTables(id, request.tables()));
    }

    @PostMapping("/{id}/preview-table")
    public ResponseEntity<Map<String, Object>> previewTable(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        String table = String.valueOf(body.getOrDefault("table", ""));
        int limit = body.get("limit") instanceof Number n ? n.intValue() : 5;
        return ResponseEntity.ok(service.previewTable(id, table, limit));
    }

    @PutMapping("/{id}/schema")
    public ResponseEntity<ErpConnectorDTO> updateSchema(@PathVariable UUID id, @RequestBody ErpConnectorDTO dto) {
        return ResponseEntity.ok(service.update(id, dto));
    }

    @PostMapping("/{id}/validate-pipelines")
    public ResponseEntity<Map<String, Object>> validatePipelines(@PathVariable UUID id) {
        var errors = service.validateEnabledPipelineTemplates(id);
        return ResponseEntity.ok(Map.of("ok", errors.isEmpty(), "errors", errors));
    }

    @GetMapping("/{id}/widget-config")
    public ResponseEntity<Map<String, Object>> getWidgetConfig(@PathVariable UUID id) {
        return ResponseEntity.ok(service.getWidgetConfig(id));
    }

    @PutMapping("/{id}/widget-config")
    public ResponseEntity<Map<String, Object>> updateWidgetConfig(
            @PathVariable UUID id,
            @RequestBody Map<String, Object> config) {
        return ResponseEntity.ok(service.updateWidgetConfig(id, config));
    }

    @GetMapping("/{id}/budget-config")
    public ResponseEntity<BudgetTemplateDTO> getBudgetConfig(@PathVariable UUID id) {
        return ResponseEntity.ok(service.getBudgetTemplate(id));
    }

    @PutMapping("/{id}/budget-config")
    public ResponseEntity<BudgetTemplateDTO> updateBudgetConfig(
            @PathVariable UUID id,
            @RequestBody BudgetTemplateDTO config) {
        return ResponseEntity.ok(service.updateBudgetTemplate(id, config));
    }
}
