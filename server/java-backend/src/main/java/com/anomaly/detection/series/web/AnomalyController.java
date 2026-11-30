package com.anomaly.detection.series.web;

import com.anomaly.detection.series.dto.AnomalyDTO;
import com.anomaly.detection.series.enums.AnomalyType;
import com.anomaly.detection.series.enums.Severity;
import com.anomaly.detection.series.service.AnomalyQueryService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/anomalies")
public class AnomalyController {

    private final AnomalyQueryService anomalyQueryService;

    public AnomalyController(AnomalyQueryService anomalyQueryService) {
        this.anomalyQueryService = anomalyQueryService;
    }

    @GetMapping
    public ResponseEntity<Page<AnomalyDTO>> getAnomalies(
            @RequestParam(required = false) AnomalyType type,
            @RequestParam(required = false) Severity severity,
            @PageableDefault(sort = "score", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(anomalyQueryService.getAnomalies(type, severity, pageable));
    }

    @GetMapping("/{id}")
    public ResponseEntity<AnomalyDTO> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(anomalyQueryService.getById(id));
    }

    @GetMapping("/summary")
    public ResponseEntity<Map<String, Long>> getSummary() {
        return ResponseEntity.ok(anomalyQueryService.getSummary());
    }

    @GetMapping("/{id}/distribution")
    public ResponseEntity<Map<String, Object>> getDistribution(@PathVariable UUID id) {
        return ResponseEntity.ok(anomalyQueryService.getDistribution(id));
    }

    @GetMapping("/aggregate")
    public ResponseEntity<Map<String, Object>> getAggregate(
            @RequestParam(required = false) AnomalyType type,
            @RequestParam(required = false) Severity severity) {
        return ResponseEntity.ok(anomalyQueryService.getAggregate(type, severity));
    }
}
