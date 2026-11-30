package com.anomaly.detection.series.web;

import com.anomaly.detection.series.dto.AutoGroupingResultDTO;
import com.anomaly.detection.series.dto.SeriesDTO;
import com.anomaly.detection.series.service.SeriesForecastService;
import com.anomaly.detection.series.service.SeriesMonthlyBehaviorService;
import com.anomaly.detection.series.service.SeriesService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.domain.PageImpl;
import jakarta.validation.Valid;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import com.anomaly.detection.series.dto.BuildPreviewRequest;
import com.anomaly.detection.series.dto.SeriesConfigRequest;

@RestController
@RequestMapping("/pipelines/{pipelineId}/series")
public class SeriesController {

    private final SeriesService seriesService;
    private final SeriesForecastService forecastService;
    private final SeriesMonthlyBehaviorService monthlyBehaviorService;

    public SeriesController(SeriesService seriesService,
                            SeriesForecastService forecastService,
                            SeriesMonthlyBehaviorService monthlyBehaviorService) {
        this.seriesService = seriesService;
        this.forecastService = forecastService;
        this.monthlyBehaviorService = monthlyBehaviorService;
    }

    private Page<SeriesDTO> paginateList(List<SeriesDTO> list, Pageable pageable) {
        int start = (int) pageable.getOffset();
        int end = Math.min((start + pageable.getPageSize()), list.size());
        List<SeriesDTO> subList = (start <= end) ? list.subList(start, end) : Collections.emptyList();
        return new PageImpl<>(subList, pageable, list.size());
    }

    @PostMapping("/build/fresh")
    public ResponseEntity<Page<SeriesDTO>> buildFresh(
            @PathVariable UUID pipelineId,
            @Valid @RequestBody BuildPreviewRequest body,
            @PageableDefault(size = 20) Pageable pageable) {
        List<SeriesDTO> all = seriesService.buildPreview(pipelineId, body.groupCols());
        return ResponseEntity.ok(paginateList(all, pageable));
    }

    @PostMapping("/auto-select")
    public ResponseEntity<AutoGroupingResultDTO> autoSelect(@PathVariable UUID pipelineId) {
        return ResponseEntity.ok(seriesService.autoSelectBestGrouping(pipelineId));
    }

    @PostMapping("/auto-confirm")
    public ResponseEntity<List<SeriesDTO>> autoConfirm(@PathVariable UUID pipelineId) {
        AutoGroupingResultDTO result = seriesService.autoSelectBestGrouping(pipelineId);
        List<SeriesDTO> confirmed = seriesService.confirm(
            pipelineId,
            result.getSelectedGroupCols(),
            java.util.Collections.emptyList(),
            java.util.Collections.emptyList());
        return ResponseEntity.ok(confirmed);
    }

    @PutMapping("/{seriesId}/config")
    public ResponseEntity<SeriesDTO> updateConfig(
            @PathVariable UUID pipelineId,
            @PathVariable UUID seriesId,
            @RequestBody SeriesConfigRequest body) {
        return ResponseEntity.ok(seriesService.updateConfig(
                seriesId,
                body.tolerancePct(),
                body.toleranceDays(),
                body.forecastStartToday(),
                body.active()));
    }

    @GetMapping
    public ResponseEntity<Page<SeriesDTO>> getAll(@PathVariable UUID pipelineId, @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(seriesService.getAllForPipeline(pipelineId, pageable));
    }

    @GetMapping("/{seriesId}")
    public ResponseEntity<SeriesDTO> getById(
            @PathVariable UUID pipelineId,
            @PathVariable UUID seriesId) {
        return ResponseEntity.ok(seriesService.getById(seriesId));
    }

    @GetMapping("/{seriesId}/forecast")
    public ResponseEntity<Map<String, Object>> getForecast(
            @PathVariable UUID pipelineId,
            @PathVariable UUID seriesId) {
        List<Map<String, Object>> forecast = forecastService.compute(seriesId);
        SeriesDTO series = seriesService.getById(seriesId);
        return ResponseEntity.ok(Map.of(
                "seriesId",      seriesId,
                "groupKey",      series.getGroupKey() != null ? series.getGroupKey() : "",
                "medianGapDays", series.getMedianGapDays() != null ? series.getMedianGapDays() : 0,
                "mu",            series.getMu() != null ? series.getMu() : 0.0,
                "tolerancePct",  series.getTolerancePct() != null ? series.getTolerancePct() : 10.0,
                "forecast",      forecast
        ));
    }

    @GetMapping("/{seriesId}/monthly-behavior")
    public ResponseEntity<Map<String, Object>> getMonthlyBehavior(
            @PathVariable UUID pipelineId,
            @PathVariable UUID seriesId) {
        return ResponseEntity.ok(monthlyBehaviorService.compute(pipelineId, seriesId));
    }

}
