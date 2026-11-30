package com.anomaly.detection.pipeline.web;

import com.anomaly.detection.pipeline.dto.AutoPipelineRequest;
import com.anomaly.detection.connector.dto.ErpConnectorDTO;
import com.anomaly.detection.document.dto.DocumentDTO;
import com.anomaly.detection.pipeline.dto.PipelineDTO;
import com.anomaly.detection.pipeline.dto.PipelineRunDTO;
import com.anomaly.detection.pipeline.dto.PipelineSettingsUpdateRequest;
import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import com.anomaly.detection.engine.python.DetectResponse;
import com.anomaly.detection.engine.adapter.DataSourceAdapter;
import com.anomaly.detection.connector.service.ErpConnectorService;
import com.anomaly.detection.pipeline.service.PipelineService;
import org.springframework.http.HttpStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import jakarta.validation.Valid;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/pipelines")
public class PipelineController {

    private static final String KEY_COLUMNS = "columns";
    private static final String KEY_SAMPLE = "sample";

    private final PipelineService pipelineService;
    private final ErpConnectorService erpConnectorService;
    private final com.anomaly.detection.series.service.MlSummaryService mlSummaryService;

    public PipelineController(PipelineService pipelineService, ErpConnectorService erpConnectorService,
                              com.anomaly.detection.series.service.MlSummaryService mlSummaryService) {
        this.pipelineService = pipelineService;
        this.erpConnectorService = erpConnectorService;
        this.mlSummaryService = mlSummaryService;
    }

    @GetMapping("/{id}/ml-summary")
    public ResponseEntity<com.anomaly.detection.series.dto.MlSummaryDTO> mlSummary(@PathVariable UUID id) {
        return ResponseEntity.ok(mlSummaryService.summarise(id));
    }

    @PostMapping
    public ResponseEntity<PipelineDTO> create(@RequestBody PipelineDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(pipelineService.create(dto));
    }

    @PostMapping("/automated")
    public ResponseEntity<PipelineDTO> createAutomated(
            @Valid @RequestBody AutoPipelineRequest request) {
        PipelineDTO dto = pipelineService.createAutomatedPipeline(request);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(dto);
    }

    @PostMapping("/source/preview-connection")
    public ResponseEntity<Map<String, Object>> previewSourceConnection(@RequestBody ErpConnectorDTO dto) {
        return ResponseEntity.ok(erpConnectorService.testConnection(dto));
    }

    @PostMapping("/source/schema")
    public ResponseEntity<Map<String, Object>> discoverSourceSchema(@RequestBody ErpConnectorDTO dto) {
        return ResponseEntity.ok(erpConnectorService.discoverSchema(dto));
    }

    @GetMapping
    public ResponseEntity<Page<PipelineDTO>> getAll(Pageable pageable) {
        return ResponseEntity.ok(pipelineService.getAll(pageable));
    }

    @GetMapping("/{id}")
    public ResponseEntity<PipelineDTO> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(pipelineService.getById(id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<PipelineDTO> update(@PathVariable UUID id, @RequestBody PipelineDTO dto) {
        return ResponseEntity.ok(pipelineService.updatePipeline(id, dto));
    }

    @PutMapping("/{id}/settings")
    public ResponseEntity<PipelineDTO> updateSettings(
            @PathVariable UUID id,
            @RequestBody PipelineSettingsUpdateRequest request) {
        return ResponseEntity.ok(pipelineService.updateSettings(id, request));
    }

    // Deep structural config edit — standalone pipelines only (rejected server-side for connector-linked).
    @PutMapping("/{id}/config")
    public ResponseEntity<PipelineDTO> saveStandaloneConfig(
            @PathVariable UUID id,
            @RequestBody PipelineConfigDTO config) {
        return ResponseEntity.ok(pipelineService.saveStandaloneConfig(id, config));
    }

    @PostMapping(value = "/{id}/preview/csv", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, Object>> previewCsv(
            @PathVariable UUID id,
            @RequestPart("file") MultipartFile file) throws Exception {

        DataSourceAdapter.PreviewResult result = pipelineService.previewCsvUpload(id, file);
        return ResponseEntity.ok(Map.of(
                KEY_COLUMNS, result.columns(),
                KEY_SAMPLE,  result.sampleRows()
        ));
    }

    @PostMapping(value = "/{id}/preview/csv-table", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, Object>> previewCsvTable(
            @PathVariable UUID id,
            @RequestParam("alias") String alias,
            @RequestPart("file") MultipartFile file) throws Exception {

        DataSourceAdapter.PreviewResult result = pipelineService.previewCsvTableUpload(id, alias, file);
        return ResponseEntity.ok(Map.of(
                KEY_COLUMNS, result.columns(),
                KEY_SAMPLE,  result.sampleRows()
        ));
    }

    @PostMapping("/{id}/preview")
    public ResponseEntity<Map<String, Object>> previewJdbcOrApi(
            @PathVariable UUID id,
            @RequestBody PipelineConfigDTO inlineConfig) {

        DataSourceAdapter.PreviewResult result = pipelineService.previewJdbcOrApi(id, inlineConfig);
        return ResponseEntity.ok(Map.of(
                KEY_COLUMNS, result.columns(),
                KEY_SAMPLE,  result.sampleRows()
        ));
    }

    @GetMapping("/{id}/runs")
    public ResponseEntity<Page<PipelineRunDTO>> getRuns(@PathVariable UUID id, Pageable pageable) {
        return ResponseEntity.ok(pipelineService.getPipelineRuns(id, pageable));
    }

    @PostMapping("/{id}/documents/check")
    public ResponseEntity<DetectResponse> checkDocument(
            @PathVariable UUID id,
            @RequestBody DocumentDTO dto) {
        return ResponseEntity.ok(pipelineService.checkDocument(id, dto));
    }

    @PostMapping("/{id}/documents/confirm")
    public ResponseEntity<DocumentDTO> confirmDocument(
            @PathVariable UUID id,
            @RequestBody DocumentDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(pipelineService.confirmDocument(id, dto));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        pipelineService.deletePipeline(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/import")
    public ResponseEntity<PipelineRunDTO> triggerImport(@PathVariable UUID id) {
        return ResponseEntity.ok(pipelineService.triggerInitialImport(id));
    }
}
