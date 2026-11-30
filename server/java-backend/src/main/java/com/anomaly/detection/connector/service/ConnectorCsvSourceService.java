package com.anomaly.detection.connector.service;

import com.anomaly.detection.connector.entity.ErpConnector;
import com.anomaly.detection.engine.adapter.CsvAdapter;
import com.anomaly.detection.engine.adapter.DataSourceAdapter;
import com.anomaly.detection.connector.repository.ErpConnectorRepository;
import com.anomaly.detection.common.util.SqlIdentifierValidator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class ConnectorCsvSourceService {

    private static final Logger log = LoggerFactory.getLogger(ConnectorCsvSourceService.class);

    private final ErpConnectorRepository connectorRepository;
    private final CsvAdapter csvAdapter;
    private final ObjectMapper objectMapper;

    @Value("${app.uploads.dir:uploads}")
    private String uploadsDir;

    @Value("${app.uploads.max-size:104857600}")
    private long maxUploadSize;

    public ConnectorCsvSourceService(ErpConnectorRepository connectorRepository,
                                     CsvAdapter csvAdapter,
                                     ObjectMapper objectMapper) {
        this.connectorRepository = connectorRepository;
        this.csvAdapter = csvAdapter;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public DataSourceAdapter.PreviewResult uploadCsvSource(UUID connectorId, String tableName, MultipartFile file) throws Exception {
        ErpConnector erp = connectorRepository.findById(connectorId)
            .orElseThrow(() -> new IllegalArgumentException("Connecteur introuvable: " + connectorId));

        if (tableName == null || tableName.isBlank()) {
            throw new IllegalArgumentException("Un nom de table est requis pour une source CSV.");
        }

        SqlIdentifierValidator.assertSafeIdentifier(tableName);

        if (file.getSize() > maxUploadSize) {
            throw new IllegalArgumentException(
                "Le fichier dépasse la taille maximale autorisée (" + (maxUploadSize / (1024 * 1024)) + " Mo).");
        }

        Path dir = Paths.get(uploadsDir);
        if (!Files.exists(dir)) Files.createDirectories(dir);
        String storedName = "connector_" + connectorId + "_" + tableName + ".csv";
        Files.copy(file.getInputStream(), dir.resolve(storedName), StandardCopyOption.REPLACE_EXISTING);

        Map<String, String> sources = readSources(erp);
        sources.put(tableName, storedName);
        erp.setCsvSourcesJson(objectMapper.writeValueAsString(sources));
        connectorRepository.save(erp);

        DataSourceAdapter.PreviewResult preview = csvAdapter.previewFromUpload(file);
        log.info("Connector {} CSV source '{}' saved as {}: {} columns",
                connectorId, tableName, storedName, preview.columns().size());
        return preview;
    }

    private Map<String, String> readSources(ErpConnector erp) {
        String json = erp.getCsvSourcesJson();
        if (json == null || json.isBlank()) return new LinkedHashMap<>();
        try {
            return objectMapper.readValue(json, new TypeReference<LinkedHashMap<String, String>>() {});
        } catch (Exception e) {
            log.warn("Connector {} has unreadable csv_sources_json, starting fresh: {}",
                    erp.getId(), e.getMessage());
            return new LinkedHashMap<>();
        }
    }
}
