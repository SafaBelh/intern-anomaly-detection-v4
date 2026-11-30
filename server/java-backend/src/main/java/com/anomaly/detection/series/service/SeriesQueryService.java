package com.anomaly.detection.series.service;

import com.anomaly.detection.common.exception.SeriesNotFoundException;
import com.anomaly.detection.config.TenantContext;
import com.anomaly.detection.series.entity.Series;
import com.anomaly.detection.series.mapper.SeriesMapper;
import com.anomaly.detection.series.dto.SeriesDTO;
import com.anomaly.detection.series.repository.SeriesRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class SeriesQueryService {

    private static final int MIN_SERIES_OBSERVATIONS = 3;

    private final SeriesRepository seriesRepository;
    private final SeriesMapper seriesMapper;
    private final SeriesGroupingSupport support;

    public SeriesQueryService(SeriesRepository seriesRepository,
            SeriesMapper seriesMapper,
            SeriesGroupingSupport support) {
        this.seriesRepository = seriesRepository;
        this.seriesMapper = seriesMapper;
        this.support = support;
    }

    @Transactional(readOnly = true)
    public Page<SeriesDTO> getAllForPipeline(UUID pipelineId, Pageable pageable) {
        UUID tenantId = TenantContext.getTenantId();
        if (TenantContext.getExternalId() != null) {
            return seriesRepository.findSufficientByTenantIdAndConnectorIdAndExternalId(
                    tenantId, TenantContext.getConnectorId(), TenantContext.getExternalId(),
                    MIN_SERIES_OBSERVATIONS, pageable)
                    .map(s -> support.enrichDTO(seriesMapper.toDTO(s), s));
        }
        return seriesRepository.findSufficientByTenantIdAndPipelineId(
                tenantId, pipelineId, MIN_SERIES_OBSERVATIONS, pageable)
                .map(s -> support.enrichDTO(seriesMapper.toDTO(s), s));
    }

    @Transactional(readOnly = true)
    public List<Series> getAllEntitiesForPipeline(UUID pipelineId, UUID tenantId) {
        return seriesRepository.findAllByTenantIdAndPipelineId(tenantId, pipelineId);
    }

    @Transactional(readOnly = true)
    public Optional<Series> getEntityByIdAndTenantId(UUID seriesId, UUID tenantId) {
        return seriesRepository.findByIdAndTenantId(seriesId, tenantId);
    }

    @Transactional(readOnly = true)
    public SeriesDTO getById(UUID seriesId) {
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
        return support.enrichDTO(seriesMapper.toDTO(series), series);
    }

    @Transactional(readOnly = true)
    public Optional<Series> resolveForDocument(UUID tenantId, UUID pipelineId,
            String groupKey,
            Map<String, String> extraFields,
            List<String> groupCols) {

        List<String> normalizedCols = support.normalizeGroupCols(groupCols);
        String extrasJson = support.buildGroupKeyExtrasJson(extraFields, normalizedCols);

        return seriesRepository
                .findActiveByGroupIdentity(tenantId, pipelineId, groupKey, extrasJson)
                .stream().findFirst();
    }

    List<String> normalizeGroupCols(List<String> groupCols) {
        return support.normalizeGroupCols(groupCols);
    }

    Map<String, String> buildGroupKeyExtrasMap(Map<String, String> extraFields, List<String> groupCols) {
        return support.buildGroupKeyExtrasMap(extraFields, groupCols);
    }

    String calculateRhythm(Integer days) {
        return support.calculateRhythm(days);
    }
}
