package com.anomaly.detection.pipeline.service;

import com.anomaly.detection.common.util.JsonUtil;
import com.anomaly.detection.common.util.SqlIdentifierValidator;
import com.anomaly.detection.config.TenantContext;
import com.anomaly.detection.engine.adapter.AdapterContext;
import com.anomaly.detection.engine.adapter.CsvAdapter;
import com.anomaly.detection.engine.adapter.DataSourceAdapter;
import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import com.anomaly.detection.pipeline.dto.config.TableConfigDTO;
import com.anomaly.detection.pipeline.repository.PipelineRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

@Service
public class PipelinePreviewService {

    private static final Logger log = LoggerFactory.getLogger(PipelinePreviewService.class);

    @Value("${app.uploads.dir:uploads}")
    private String uploadsDirProperty;

    @Value("${app.uploads.max-size:104857600}")
    private long maxUploadSize;

    private final PipelineRepository pipelineRepository;
    private final CsvAdapter csvAdapter;
    private final AdapterContext adapterContext;
    private final PipelineConfigService configService;
    private final ObjectMapper objectMapper;

    public PipelinePreviewService(PipelineRepository pipelineRepository,
                                  CsvAdapter csvAdapter,
                                  AdapterContext adapterContext,
                                  PipelineConfigService configService,
                                  ObjectMapper objectMapper) {
        this.pipelineRepository = pipelineRepository;
        this.csvAdapter = csvAdapter;
        this.adapterContext = adapterContext;
        this.configService = configService;
        this.objectMapper = objectMapper;
    }

    DataSourceAdapter.PreviewResult previewCsvUpload(UUID pipelineId, MultipartFile file) throws Exception {
        UUID tenantId = TenantContext.getTenantId();
        Pipeline pipeline = configService.loadPipeline(pipelineId, tenantId);

        if (file.getSize() > maxUploadSize) {
            throw new IllegalArgumentException(
                    "Le fichier dépasse la taille maximale autorisée (" + (maxUploadSize / (1024 * 1024)) + " Mo).");
        }

        java.nio.file.Path uploadDir = java.nio.file.Paths.get(uploadsDirProperty);
        if (!java.nio.file.Files.exists(uploadDir)) {
            java.nio.file.Files.createDirectories(uploadDir);
        }
        java.nio.file.Path filePath = uploadDir.resolve(pipelineId + ".csv");
        java.nio.file.Files.copy(file.getInputStream(), filePath, java.nio.file.StandardCopyOption.REPLACE_EXISTING);

        PipelineConfigDTO config = configService.deserializeConfig(pipeline);
        config.setCsvFilePath(pipelineId + ".csv");
        pipeline.setConfigJson(JsonUtil.write(objectMapper, config));
        pipelineRepository.save(pipeline);

        DataSourceAdapter.PreviewResult preview = csvAdapter.previewFromUpload(file);
        log.info("CSV preview & saved to {}: {} columns, {} sample rows for pipeline {}",
                filePath, preview.columns().size(), preview.sampleRows().size(), pipelineId);
        return preview;
    }

    DataSourceAdapter.PreviewResult previewCsvTableUpload(UUID pipelineId, String alias, MultipartFile file) throws Exception {
        UUID tenantId = TenantContext.getTenantId();
        Pipeline pipeline = configService.loadPipeline(pipelineId, tenantId);

        if (alias == null || alias.isBlank()) {
            throw new IllegalArgumentException("Un alias de table est requis pour une source CSV jointe.");
        }

        SqlIdentifierValidator.assertSafeIdentifier(alias);

        if (file.getSize() > maxUploadSize) {
            throw new IllegalArgumentException(
                    "Le fichier dépasse la taille maximale autorisée (" + (maxUploadSize / (1024 * 1024)) + " Mo).");
        }

        java.nio.file.Path uploadDir = java.nio.file.Paths.get(uploadsDirProperty);
        if (!java.nio.file.Files.exists(uploadDir)) {
            java.nio.file.Files.createDirectories(uploadDir);
        }
        String storedName = pipelineId + "_" + alias + ".csv";
        java.nio.file.Path filePath = uploadDir.resolve(storedName);
        java.nio.file.Files.copy(file.getInputStream(), filePath, java.nio.file.StandardCopyOption.REPLACE_EXISTING);

        PipelineConfigDTO config = configService.deserializeConfig(pipeline);
        upsertCsvTable(config, alias, storedName);
        pipeline.setConfigJson(JsonUtil.write(objectMapper, config));
        pipelineRepository.save(pipeline);

        DataSourceAdapter.PreviewResult preview = csvAdapter.previewFromUpload(file);
        log.info("CSV table '{}' saved to {}: {} columns for pipeline {}",
                alias, filePath, preview.columns().size(), pipelineId);
        return preview;
    }

    DataSourceAdapter.PreviewResult previewJdbcOrApi(UUID pipelineId, PipelineConfigDTO inlineConfig) {
        UUID tenantId = TenantContext.getTenantId();
        Pipeline pipeline = configService.loadPipeline(pipelineId, tenantId);

        PipelineConfigDTO config = configService.deserializeConfig(pipeline);
        configService.mergeConnectionConfig(config, inlineConfig);
        pipeline.setConfigJson(JsonUtil.write(objectMapper, config));
        pipelineRepository.save(pipeline);

        DataSourceAdapter adapter = adapterContext.getAdapter(pipeline.getSourceType());
        DataSourceAdapter.PreviewResult preview = adapter.preview(config);
        log.info("JDBC/API preview: {} columns, {} sample rows for pipeline {}",
                preview.columns().size(), preview.sampleRows().size(), pipelineId);
        return preview;
    }

    private void upsertCsvTable(PipelineConfigDTO config, String alias, String storedName) {
        if (config.getTables() == null) config.setTables(new java.util.ArrayList<>());
        TableConfigDTO existing = config.getTables().stream()
                .filter(t -> alias.equalsIgnoreCase(t.getAlias()) || alias.equalsIgnoreCase(t.getName()))
                .findFirst().orElse(null);
        if (existing == null) {
            TableConfigDTO table = new TableConfigDTO();
            table.setName(alias);
            table.setAlias(alias);
            table.setCsvFilePath(storedName);
            config.getTables().add(table);
        } else {
            existing.setCsvFilePath(storedName);
            if (existing.getAlias() == null || existing.getAlias().isBlank()) existing.setAlias(alias);
        }
    }
}
