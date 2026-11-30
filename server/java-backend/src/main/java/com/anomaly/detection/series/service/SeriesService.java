package com.anomaly.detection.series.service;

import com.anomaly.detection.series.dto.AutoGroupingResultDTO;
import com.anomaly.detection.series.dto.SeriesDTO;
import com.anomaly.detection.series.entity.Series;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class SeriesService {

    private final SeriesStatsService statsService;
    private final SeriesLifecycleService lifecycleService;
    private final SeriesQueryService queryService;

    public SeriesService(SeriesStatsService statsService,
            SeriesLifecycleService lifecycleService,
            SeriesQueryService queryService) {
        this.statsService = statsService;
        this.lifecycleService = lifecycleService;
        this.queryService = queryService;
    }

    @Transactional(readOnly = true)
    public List<SeriesDTO> buildPreview(UUID pipelineId, List<String> groupCols) {
        return statsService.buildPreview(pipelineId, groupCols);
    }

    @Transactional
    public List<SeriesDTO> confirm(UUID pipelineId, List<String> groupCols,
            List<String> deactivatedGroupKeys,
            List<UUID> ignoredDocumentIds) {
        return lifecycleService.confirm(pipelineId, groupCols, deactivatedGroupKeys, ignoredDocumentIds);
    }

    @Transactional
    public SeriesDTO updateConfig(UUID seriesId, Double tolerancePct, Integer toleranceDays,
            Boolean forecastStartToday, Boolean active) {
        return lifecycleService.updateConfig(seriesId, tolerancePct, toleranceDays, forecastStartToday, active);
    }

    @Transactional(readOnly = true)
    public Page<SeriesDTO> getAllForPipeline(UUID pipelineId, Pageable pageable) {
        return queryService.getAllForPipeline(pipelineId, pageable);
    }

    @Transactional(readOnly = true)
    public List<Series> getAllEntitiesForPipeline(UUID pipelineId, UUID tenantId) {
        return queryService.getAllEntitiesForPipeline(pipelineId, tenantId);
    }

    @Transactional
    public void save(Series series) {
        lifecycleService.save(series);
    }

    @Transactional
    public void saveAll(Collection<Series> seriesList) {
        lifecycleService.saveAll(seriesList);
    }

    @Transactional(readOnly = true)
    public Optional<Series> getEntityByIdAndTenantId(UUID seriesId, UUID tenantId) {
        return queryService.getEntityByIdAndTenantId(seriesId, tenantId);
    }

    @Transactional(readOnly = true)
    public SeriesDTO getById(UUID seriesId) {
        return queryService.getById(seriesId);
    }

    @Transactional(readOnly = true)
    public Optional<Series> resolveForDocument(UUID tenantId, UUID pipelineId,
            String groupKey,
            Map<String, String> extraFields,
            List<String> groupCols) {
        return queryService.resolveForDocument(tenantId, pipelineId, groupKey, extraFields, groupCols);
    }

    @Transactional
    public void refreshCommandeSeriesStats(UUID pipelineId, UUID tenantId) {
        statsService.refreshCommandeSeriesStats(pipelineId, tenantId);
    }

    @Transactional(readOnly = true)
    public AutoGroupingResultDTO autoSelectBestGrouping(UUID pipelineId) {
        return statsService.autoSelectBestGrouping(pipelineId);
    }
}
