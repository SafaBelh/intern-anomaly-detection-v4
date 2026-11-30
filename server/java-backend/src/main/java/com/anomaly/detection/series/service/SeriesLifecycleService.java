package com.anomaly.detection.series.service;

import com.anomaly.detection.common.exception.PipelineNotFoundException;
import com.anomaly.detection.common.exception.SeriesNotFoundException;
import com.anomaly.detection.common.util.JsonUtil;
import com.anomaly.detection.config.TenantContext;
import com.anomaly.detection.document.entity.Document;
import com.anomaly.detection.document.enums.DocumentStatus;
import com.anomaly.detection.document.repository.DocumentRepository;
import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import com.anomaly.detection.pipeline.repository.PipelineRepository;
import com.anomaly.detection.series.entity.Series;
import com.anomaly.detection.series.mapper.SeriesMapper;
import com.anomaly.detection.series.enums.SeriesState;
import com.anomaly.detection.series.dto.SeriesDTO;
import com.anomaly.detection.series.repository.SeriesRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class SeriesLifecycleService {

    private static final Logger log = LoggerFactory.getLogger(SeriesLifecycleService.class);

    private static final int MIN_INVOICES_FOR_READY = 3;
    private static final int DORMANT_AFTER_YEARS = 3;

    private final PipelineRepository pipelineRepository;
    private final SeriesRepository seriesRepository;
    private final DocumentRepository documentRepository;
    private final SeriesMapper seriesMapper;
    private final ObjectMapper objectMapper;
    private final SeriesStatsService statsService;
    private final SeriesGroupingSupport support;

    public SeriesLifecycleService(PipelineRepository pipelineRepository,
            SeriesRepository seriesRepository,
            DocumentRepository documentRepository,
            SeriesMapper seriesMapper,
            ObjectMapper objectMapper,
            SeriesStatsService statsService,
            SeriesGroupingSupport support) {
        this.pipelineRepository = pipelineRepository;
        this.seriesRepository = seriesRepository;
        this.documentRepository = documentRepository;
        this.seriesMapper = seriesMapper;
        this.objectMapper = objectMapper;
        this.statsService = statsService;
        this.support = support;
    }

    @Transactional
    public List<SeriesDTO> confirm(UUID pipelineId, List<String> groupCols,
            List<String> deactivatedGroupKeys,
            List<UUID> ignoredDocumentIds) {
        UUID tenantId = TenantContext.getTenantId();
        Pipeline pipeline = loadPipeline(pipelineId, tenantId);
        PipelineConfigDTO config = deserializeConfig(pipeline);

        groupCols = support.normalizeGroupCols(groupCols);
        List<SeriesDTO> computed = statsService.buildPreviewFromImported(pipelineId, groupCols);

        validateComputedSeries(computed, tenantId, pipelineId);

        seriesRepository.deleteAllByPipelineIdAndTenantId(pipelineId, tenantId);

        double cfgTolPct = config != null && config.getTolerancePct() != null ? config.getTolerancePct() : 10.0;
        int cfgTolDays = config != null && config.getToleranceDays() != null ? config.getToleranceDays() : 10;

        List<Series> saved = new ArrayList<>();
        for (SeriesDTO dto : computed) {
            Series savedSeries = seriesRepository.save(seriesEntity(dto, tenantId, pipelineId, groupCols, deactivatedGroupKeys, cfgTolPct, cfgTolDays));
            saved.add(savedSeries);
            linkSeriesDocuments(dto, tenantId, savedSeries);
            markAutoNoise(dto, tenantId, savedSeries.getId());
        }

        markManualIgnored(computed, ignoredDocumentIds, tenantId);
        saveGroupConfig(pipeline, config, groupCols);

        log.info("Confirmed {} series for pipeline {} tenant {}", saved.size(), pipelineId, tenantId);
        return saved.stream().map(seriesMapper::toDTO).toList();
    }

    private void validateComputedSeries(List<SeriesDTO> computed, UUID tenantId, UUID pipelineId) {
        if (computed.isEmpty() && documentRepository.findMaxDocumentDate(tenantId, pipelineId) != null) {
            throw new IllegalStateException(
                "Impossible de construire les séries (calcul vide malgré des factures importées) — séries existantes conservées.");
        }
    }

    private Series seriesEntity(SeriesDTO dto, UUID tenantId, UUID pipelineId, List<String> groupCols,
            List<String> deactivatedGroupKeys, double cfgTolPct, int cfgTolDays) {
        Series entity = new Series();
        entity.setTenantId(tenantId);
        entity.setPipelineId(pipelineId);
        entity.setGroupKey(dto.getGroupKey());
        entity.setGroupLabel(dto.getGroupLabel());
        entity.setGroupCols(JsonUtil.write(objectMapper, groupCols));
        entity.setN(dto.getN());
        entity.setMu(dto.getMu());
        entity.setSigma(dto.getSigma() != null ? dto.getSigma() : 0.0);
        entity.setCv(dto.getCv() != null ? dto.getCv() : 0.0);
        entity.setMedianGapDays(dto.getMedianGapDays());
        entity.setLastDate(dto.getLastDate());
        entity.setMonthlyMu(dto.getMonthlyMuMap() != null ? JsonUtil.write(objectMapper, dto.getMonthlyMuMap()) : null);
        entity.setTolerancePct(cfgTolPct);
        entity.setToleranceDays(cfgTolDays);
        entity.setUseSeasonality(Boolean.TRUE.equals(dto.getUseSeasonality()));
        entity.setForecastStartToday(false);
        entity.setGroupKeyExtras(support.buildGroupKeyExtrasJsonFromDTO(dto, groupCols));
        entity.setActive(!isDeactivated(dto, deactivatedGroupKeys));
        entity.setState(seriesState(dto));
        return entity;
    }

    private boolean isDeactivated(SeriesDTO dto, List<String> deactivatedGroupKeys) {
        return deactivatedGroupKeys != null && deactivatedGroupKeys.contains(dto.getGroupKey());
    }

    private SeriesState seriesState(SeriesDTO dto) {
        LocalDate lastActivity = dto.getLastDate();
        if (lastActivity != null && lastActivity.isBefore(LocalDate.now(ZoneId.systemDefault()).minusYears(DORMANT_AFTER_YEARS))) {
            return SeriesState.DORMANT;
        }
        int documentCount = dto.getN() != null ? dto.getN() : 0;
        return documentCount >= MIN_INVOICES_FOR_READY ? SeriesState.READY : SeriesState.LEARNING;
    }

    private void linkSeriesDocuments(SeriesDTO dto, UUID tenantId, Series savedSeries) {
        if (dto.getActiveDocumentIds() == null || dto.getActiveDocumentIds().isEmpty()) return;
        documentRepository.markActiveWithSeries(dto.getActiveDocumentIds(), tenantId, savedSeries.getId());
        log.info("Linked {} active documents to series {} ({})",
                dto.getActiveDocumentIds().size(), savedSeries.getId(), dto.getGroupKey());
        List<Document> activeDocuments = documentRepository.findAllById(dto.getActiveDocumentIds());
        savedSeries.setLastReceivedDate(maxDate(activeDocuments));
        savedSeries.setLastValidatedDate(maxValidatedDate(activeDocuments));
        seriesRepository.save(savedSeries);
    }

    private LocalDate maxDate(List<Document> documents) {
        return documents.stream().map(Document::getDate).max(LocalDate::compareTo).orElse(null);
    }

    private LocalDate maxValidatedDate(List<Document> documents) {
        return documents.stream().filter(Document::isFinal).map(Document::getDate).max(LocalDate::compareTo).orElse(null);
    }

    private void markAutoNoise(SeriesDTO dto, UUID tenantId, UUID seriesId) {
        if (dto.getIgnoredDocumentIds() == null || dto.getIgnoredDocumentIds().isEmpty()) return;
        documentRepository.markNoiseWithSeries(dto.getIgnoredDocumentIds(), tenantId,
                DocumentStatus.NOISE, "Auto-removed by clustering: cluster below the configured minimum size", seriesId);
    }

    private void markManualIgnored(List<SeriesDTO> computed, List<UUID> ignoredDocumentIds, UUID tenantId) {
        Set<UUID> autoNoiseIds = autoNoiseIds(computed);
        Set<UUID> manualIgnoredIds = new HashSet<>();
        if (ignoredDocumentIds != null) manualIgnoredIds.addAll(ignoredDocumentIds);
        manualIgnoredIds.removeAll(autoNoiseIds);
        if (!autoNoiseIds.isEmpty()) {
            log.info("Marked {} documents as NOISE (auto-detected, linked to series) for tenant {}", autoNoiseIds.size(), tenantId);
        }
        if (!manualIgnoredIds.isEmpty()) {
            List<UUID> manualList = new ArrayList<>(manualIgnoredIds);
            documentRepository.markIgnoredWithStatus(manualList, tenantId,
                    DocumentStatus.NOISE, "Manually excluded during series configuration");
            log.info("Marked {} documents as manually excluded for tenant {}", manualList.size(), tenantId);
        }
    }

    private Set<UUID> autoNoiseIds(List<SeriesDTO> computed) {
        Set<UUID> autoNoiseIds = new HashSet<>();
        for (SeriesDTO dto : computed) {
            if (dto.getIgnoredDocumentIds() != null) autoNoiseIds.addAll(dto.getIgnoredDocumentIds());
        }
        return autoNoiseIds;
    }

    private void saveGroupConfig(Pipeline pipeline, PipelineConfigDTO config, List<String> groupCols) {
        config.setGroupCols(groupCols);
        pipeline.setConfigJson(JsonUtil.write(objectMapper, config));
        pipelineRepository.save(pipeline);
    }

    @Transactional
    public SeriesDTO updateConfig(UUID seriesId, Double tolerancePct, Integer toleranceDays,
            Boolean forecastStartToday, Boolean active) {
        UUID tenantId = TenantContext.getTenantId();
        Series series = seriesRepository.findByIdAndTenantId(seriesId, tenantId)
                .orElseThrow(() -> new SeriesNotFoundException(seriesId.toString()));

        if (TenantContext.getExternalId() != null
                && (series.getExternalId() == null
                    || !series.getExternalId().equals(TenantContext.getExternalId())
                    || series.getConnectorId() == null
                    || !series.getConnectorId().equals(TenantContext.getConnectorId()))) {
            throw new SecurityException("Access denied: series mismatch for ERP connection");
        }

        if (tolerancePct != null)
            series.setTolerancePct(tolerancePct);
        if (toleranceDays != null)
            series.setToleranceDays(toleranceDays);
        if (forecastStartToday != null)
            series.setForecastStartToday(forecastStartToday);
        if (active != null)
            series.setActive(active);

        seriesRepository.save(series);
        log.info("Updated config for series {} (tol_pct={}, tol_days={})", seriesId, tolerancePct, toleranceDays);
        return support.enrichDTO(seriesMapper.toDTO(series), series);
    }

    @Transactional
    public void save(Series series) {
        seriesRepository.save(series);
    }

    @Transactional
    public void saveAll(Collection<Series> seriesList) {
        seriesRepository.saveAll(seriesList);
    }

    private Pipeline loadPipeline(UUID pipelineId, UUID tenantId) {
        return pipelineRepository.findByIdAndTenantId(pipelineId, tenantId)
                .orElseThrow(() -> new PipelineNotFoundException(pipelineId.toString()));
    }

    private PipelineConfigDTO deserializeConfig(Pipeline pipeline) {
        try {
            return objectMapper.readValue(pipeline.getConfigJson(), PipelineConfigDTO.class);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to deserialize pipeline config: " + e.getMessage(), e);
        }
    }
}
