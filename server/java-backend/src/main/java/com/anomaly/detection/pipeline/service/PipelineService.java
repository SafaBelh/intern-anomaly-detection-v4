package com.anomaly.detection.pipeline.service;

import com.anomaly.detection.document.dto.DocumentDTO;
import com.anomaly.detection.engine.adapter.DataSourceAdapter;
import com.anomaly.detection.engine.python.DetectResponse;
import com.anomaly.detection.pipeline.dto.AutoPipelineRequest;
import com.anomaly.detection.pipeline.dto.PipelineDTO;
import com.anomaly.detection.pipeline.dto.PipelineRunDTO;
import com.anomaly.detection.pipeline.dto.PipelineSettingsUpdateRequest;
import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

@Service
public class PipelineService {

    private final PipelineCrudService crudService;
    private final PipelinePreviewService previewService;
    private final PipelineAutomationService automationService;
    private final PipelineDocumentService documentService;
    private final PipelineDeletionService deletionService;

    public PipelineService(PipelineCrudService crudService,
                           PipelinePreviewService previewService,
                           PipelineAutomationService automationService,
                           PipelineDocumentService documentService,
                           PipelineDeletionService deletionService) {
        this.crudService = crudService;
        this.previewService = previewService;
        this.automationService = automationService;
        this.documentService = documentService;
        this.deletionService = deletionService;
    }

    @Transactional
    public PipelineDTO create(PipelineDTO dto) {
        return crudService.create(dto);
    }

    @Transactional(readOnly = true)
    public Page<PipelineDTO> getAll(Pageable pageable) {
        return crudService.getAll(pageable);
    }

    @Transactional
    public PipelineDTO updatePipeline(UUID pipelineId, PipelineDTO dto) {
        return crudService.updatePipeline(pipelineId, dto);
    }

    @Transactional
    public PipelineDTO updateSettings(UUID pipelineId, PipelineSettingsUpdateRequest request) {
        return crudService.updateSettings(pipelineId, request);
    }

    // Deep structural config edit — standalone pipelines only (see PipelineCrudService).
    @Transactional
    public PipelineDTO saveStandaloneConfig(UUID pipelineId, PipelineConfigDTO config) {
        return crudService.saveStandaloneConfig(pipelineId, config);
    }

    @Transactional(readOnly = true)
    public PipelineDTO getById(UUID pipelineId) {
        return crudService.getById(pipelineId);
    }

    @Transactional
    public DataSourceAdapter.PreviewResult previewCsvUpload(UUID pipelineId, MultipartFile file) throws Exception {
        return previewService.previewCsvUpload(pipelineId, file);
    }

    @Transactional
    public DataSourceAdapter.PreviewResult previewCsvTableUpload(UUID pipelineId, String alias, MultipartFile file) throws Exception {
        return previewService.previewCsvTableUpload(pipelineId, alias, file);
    }

    @Transactional
    public DataSourceAdapter.PreviewResult previewJdbcOrApi(UUID pipelineId, PipelineConfigDTO inlineConfig) {
        return previewService.previewJdbcOrApi(pipelineId, inlineConfig);
    }

    @Transactional
    public PipelineRunDTO triggerInitialImport(UUID pipelineId) {
        return automationService.triggerInitialImport(pipelineId);
    }

    public DetectResponse checkDocument(UUID pipelineId, DocumentDTO dto) {
        return documentService.checkDocument(pipelineId, dto);
    }

    public java.util.List<java.util.Map<String, Object>> scoreCheckSchema(UUID pipelineId) {
        return documentService.scoreCheckSchema(pipelineId);
    }

    @Transactional
    public DocumentDTO confirmDocument(UUID pipelineId, DocumentDTO dto) {
        return documentService.confirmDocument(pipelineId, dto);
    }

    @Transactional
    public void deletePipeline(UUID pipelineId) {
        deletionService.deletePipeline(pipelineId);
    }

    @Transactional(readOnly = true)
    public Page<PipelineRunDTO> getPipelineRuns(UUID pipelineId, Pageable pageable) {
        return crudService.getPipelineRuns(pipelineId, pageable);
    }

    @Transactional
    public com.anomaly.detection.pipeline.dto.PipelineDTO createAutomatedPipeline(AutoPipelineRequest request) {
        return automationService.createAutomatedPipeline(request);
    }
}
