package com.anomaly.detection.connector.service;

import com.anomaly.detection.connector.entity.ErpConnector;
import com.anomaly.detection.connector.repository.ErpConnectorRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class WidgetConfigService {

    private final ErpConnectorRepository repository;
    private final ObjectMapper objectMapper;

    public WidgetConfigService(ErpConnectorRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getWidgetConfig(UUID id) {
        ErpConnector entity = getConnector(id);
        String json = entity.getWidgetConfigJson();
        if (json == null || json.isBlank()) return new LinkedHashMap<>();
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {});
        } catch (Exception _) {
            return new LinkedHashMap<>();
        }
    }

    @Transactional
    public Map<String, Object> updateWidgetConfig(UUID id, Map<String, Object> config) {
        ErpConnector entity = getConnector(id);
        Map<String, Object> value = config != null ? config : new LinkedHashMap<>();
        try {
            entity.setWidgetConfigJson(objectMapper.writeValueAsString(value));
        } catch (Exception _) {
            throw new IllegalArgumentException("Configuration widget invalide.");
        }
        repository.save(entity);
        return value;
    }

    private ErpConnector getConnector(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Connecteur introuvable : " + id));
    }
}
