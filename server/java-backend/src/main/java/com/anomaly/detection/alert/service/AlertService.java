package com.anomaly.detection.alert.service;
import com.anomaly.detection.alert.repository.AlertRepository;
import com.anomaly.detection.alert.dto.AlertDTO;

import com.anomaly.detection.config.TenantContext;
import com.anomaly.detection.alert.entity.Alert;
import com.anomaly.detection.series.entity.Anomaly;
import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.series.entity.Series;
import com.anomaly.detection.document.entity.Document;
import com.anomaly.detection.alert.enums.AlertStatus;
import com.anomaly.detection.series.enums.AnomalyType;
import com.anomaly.detection.common.exception.AlertNotFoundException;
import com.anomaly.detection.alert.mapper.AlertMapper;
import com.anomaly.detection.pipeline.repository.PipelineRepository;
import com.anomaly.detection.series.repository.SeriesRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

@Service
public class AlertService {

    private static final Logger log = LoggerFactory.getLogger(AlertService.class);

    private final AlertRepository alertRepository;
    private final SeriesRepository seriesRepository;
    private final PipelineRepository pipelineRepository;
    private final AlertMapper alertMapper;

    @Value("${detection.alert-score-threshold:60}")
    private double alertScoreThreshold;

    public AlertService(AlertRepository alertRepository,
                        SeriesRepository seriesRepository,
                        PipelineRepository pipelineRepository,
                        AlertMapper alertMapper) {
        this.alertRepository = alertRepository;
        this.seriesRepository = seriesRepository;
        this.pipelineRepository = pipelineRepository;
        this.alertMapper = alertMapper;
    }

    @Transactional(readOnly = true)
    public boolean hasPendingMissingAlert(UUID seriesId, UUID tenantId) {

        int windowDays = resolveWindowDays(seriesId, tenantId);
        return alertRepository.existsByTenantIdAndSeriesIdAndAnomalyTypeAndStatusInAndDetectionDateAfter(
                tenantId, seriesId, AnomalyType.MISSING,
                List.of(AlertStatus.PENDING, AlertStatus.CONFIRMED),
                LocalDate.now(ZoneId.systemDefault()).minusDays(windowDays));
    }

    private int resolveWindowDays(UUID seriesId, UUID tenantId) {
        return seriesRepository.findByIdAndTenantId(seriesId, tenantId)
                .map(s -> s.getMedianGapDays() != null && s.getMedianGapDays() > 0
                        ? s.getMedianGapDays() * 2
                        : 30)
                .orElse(30);
    }

    @Transactional
    public Optional<Alert> createIfNeeded(Anomaly anomaly, Document document, Double actualAmount, UUID tenantId, UUID pipelineId) {

        if (anomaly.getScore() != null && anomaly.getScore() < alertScoreThreshold) {
            return Optional.empty();
        }

        LocalDate today = LocalDate.now(ZoneId.systemDefault());

        int windowDays = resolveWindowDays(anomaly.getSeriesId(), tenantId);
        LocalDate windowStart = today.minusDays(windowDays);
        List<AlertStatus> activeStatuses = List.of(AlertStatus.PENDING, AlertStatus.CONFIRMED, AlertStatus.IGNORED);

        if (documentAlertAlreadyExists(anomaly, document, tenantId, windowStart, activeStatuses, windowDays)) {
            return Optional.empty();
        }

        if (missingAlertAlreadyExists(anomaly, tenantId, windowStart, activeStatuses)) {
            return Optional.empty();
        }

        Alert alert = buildAlert(anomaly, document, actualAmount, tenantId, pipelineId, today);

        Alert saved = alertRepository.save(alert);
        log.debug("Alert created: id={} type={} severity={} series={} pipeline={}",
                saved.getId(), saved.getAnomalyType(), saved.getSeverity(), saved.getSeriesId(), pipelineId);
        return Optional.of(saved);
    }

    // Document-linked alert to create in a batch (AMOUNT/RHYTHM_EXTRA from run-time scoring).
    public record AlertCandidate(Anomaly anomaly, Document document, Double amount) {}

    // Batched alternative to createIfNeeded for a whole run: ONE transaction, ONE dedup query,
    // ONE saveAll — instead of a transaction + several queries + an insert per anomaly. This is
    // what lets a run with tens of thousands of anomalies complete in seconds rather than minutes.
    // Dedup is by (documentId, anomalyType) over active alerts; MISSING/volume alerts still go
    // through createIfNeeded (their counts are per-series, not per-document).
    @Transactional
    public int createBatch(List<AlertCandidate> candidates, UUID tenantId, UUID pipelineId) {
        if (candidates == null || candidates.isEmpty()) return 0;
        LocalDate today = LocalDate.now(ZoneId.systemDefault());
        List<AlertStatus> activeStatuses = List.of(AlertStatus.PENDING, AlertStatus.CONFIRMED, AlertStatus.IGNORED);

        List<AlertCandidate> eligible = candidates.stream()
                .filter(c -> c.document() != null
                        && (c.anomaly().getScore() == null || c.anomaly().getScore() >= alertScoreThreshold))
                .toList();
        if (eligible.isEmpty()) return 0;

        // One query to find which of these documents already have an active alert of the same type.
        List<UUID> docIds = eligible.stream().map(c -> c.document().getId())
                .filter(java.util.Objects::nonNull).distinct().toList();
        java.util.Set<String> alreadyAlerted = new java.util.HashSet<>();
        if (!docIds.isEmpty()) {
            for (Alert a : alertRepository.findAllByTenantIdAndDocumentIdInAndStatusIn(tenantId, docIds, activeStatuses)) {
                alreadyAlerted.add(a.getDocumentId() + "|" + a.getAnomalyType());
            }
        }

        List<Alert> toSave = new ArrayList<>();
        for (AlertCandidate c : eligible) {
            String key = c.document().getId() + "|" + c.anomaly().getAnomalyType();
            if (!alreadyAlerted.add(key)) continue; // skip if persisted OR duplicate within this batch
            toSave.add(buildAlert(c.anomaly(), c.document(), c.amount(), tenantId, pipelineId, today));
        }
        if (toSave.isEmpty()) return 0;
        alertRepository.saveAll(toSave);
        log.info("Created {} alert(s) (batch) for pipeline {}", toSave.size(), pipelineId);
        return toSave.size();
    }

    private boolean documentAlertAlreadyExists(Anomaly anomaly, Document document, UUID tenantId,
                                               LocalDate windowStart, List<AlertStatus> activeStatuses,
                                               int windowDays) {
        if (document == null || anomaly.getAnomalyType() == AnomalyType.MISSING) return false;

        boolean existsById = alertRepository
                .existsByTenantIdAndSeriesIdAndAnomalyTypeAndDocumentIdAndStatusInAndDetectionDateAfter(
                        tenantId, anomaly.getSeriesId(), anomaly.getAnomalyType(),
                        document.getId(), activeStatuses, windowStart);
        if (existsById) {
            log.debug("Alert already exists for Document {} — skipping", document.getId());
            return true;
        }

        if (anomaly.getAnomalyType() != AnomalyType.RHYTHM_EXTRA) return false;
        boolean existsByData = alertRepository.existsByBusinessData(
                tenantId, anomaly.getSeriesId(), AnomalyType.RHYTHM_EXTRA,
                document.getAmount(), document.getDate(),
                List.of(AlertStatus.PENDING, AlertStatus.CONFIRMED, AlertStatus.REJECTED),
                LocalDate.now(ZoneId.systemDefault()).minusDays(windowDays));
        if (!existsByData) return false;
        log.debug("Rhythm-extra alert already exists for same data (amount={}, date={}) — skipping",
                document.getAmount(), document.getDate());
        return true;
    }

    private boolean missingAlertAlreadyExists(Anomaly anomaly, UUID tenantId, LocalDate windowStart,
                                              List<AlertStatus> activeStatuses) {
        if (anomaly.getAnomalyType() != AnomalyType.MISSING) return false;
        boolean exists = alertRepository
                .existsByTenantIdAndSeriesIdAndAnomalyTypeAndStatusInAndDetectionDateAfter(
                        tenantId, anomaly.getSeriesId(), AnomalyType.MISSING,
                        activeStatuses, windowStart);
        if (!exists) return false;
        log.debug("Missing alert already exists for series {} — skipping", anomaly.getSeriesId());
        return true;
    }

    private Alert buildAlert(Anomaly anomaly, Document document, Double actualAmount,
                             UUID tenantId, UUID pipelineId, LocalDate today) {
        Alert alert = new Alert();
        alert.setTenantId(tenantId);
        alert.setPipelineId(pipelineId);
        alert.setSeriesId(anomaly.getSeriesId());
        alert.setAnomaly(anomaly);
        alert.setDocumentId(document != null ? document.getId() : null);
        alert.setAnomalyType(anomaly.getAnomalyType());
        alert.setScore(anomaly.getScore());
        alert.setSeverity(anomaly.getSeverity());
        alert.setExplanation(anomaly.getExplanation());
        alert.setDetectionDate(today);
        alert.setActualAmount(actualAmount);
        alert.setReferenceMu(anomaly.getReferenceMu());
        alert.setMaxAcceptable(anomaly.getMaxAcceptable());
        alert.setStatus(AlertStatus.PENDING);
        if (TenantContext.getConnectorId() != null) alert.setConnectorId(TenantContext.getConnectorId());
        if (TenantContext.getExternalId() != null) alert.setExternalId(TenantContext.getExternalId());
        return alert;
    }

    @Transactional(readOnly = true)
    public Page<AlertDTO> getByStatus(AlertStatus status, Pageable pageable) {
        return getFilteredAlerts(status, null, null, null, null, pageable);
    }

    @Transactional(readOnly = true)
    public Page<AlertDTO> getByStatus(AlertStatus status, UUID pipelineId, Pageable pageable) {
        return getFilteredAlerts(status, pipelineId, null, null, null, pageable);
    }

    @Transactional(readOnly = true)
    public Page<AlertDTO> getFilteredAlerts(AlertStatus status, UUID pipelineId, AnomalyType type, LocalDate startDate, LocalDate endDate, Pageable pageable) {
        UUID tenantId = TenantContext.getTenantId();
        UUID connectorId;
        if (TenantContext.getExternalId() != null) {
            connectorId = TenantContext.getConnectorId();
        } else if (pipelineId != null) {
            connectorId = pipelineRepository.findById(pipelineId)
                    .map(Pipeline::getConnectorId).orElse(null);
        } else {
            connectorId = null;
        }
        String externalId = TenantContext.getExternalId();

        Page<Alert> alerts = alertRepository.findFiltered(
                tenantId, status, pipelineId, type, startDate, endDate, connectorId, externalId, pageable);

        List<UUID> seriesIds = alerts.stream().map(Alert::getSeriesId).distinct().toList();
        Map<UUID, Series> seriesMap = seriesRepository.findAllById(seriesIds).stream()
                .collect(Collectors.toMap(Series::getId, s -> s));

        return alerts.map(a -> enrich(alertMapper.toDTO(a), seriesMap.get(a.getSeriesId())));
    }

    @Transactional(readOnly = true)
    public AlertDTO getById(UUID alertId) {
        UUID tenantId = TenantContext.getTenantId();
        Alert alert;
        if (TenantContext.getExternalId() != null) {
            alert = alertRepository.findByIdAndTenantIdAndConnectorIdAndExternalId(
                    alertId, tenantId, TenantContext.getConnectorId(), TenantContext.getExternalId())
                    .orElseThrow(() -> new AlertNotFoundException(alertId.toString()));
        } else {
            alert = alertRepository.findByIdAndTenantId(alertId, tenantId)
                    .orElseThrow(() -> new AlertNotFoundException(alertId.toString()));
        }
        Series series = seriesRepository.findById(alert.getSeriesId()).orElse(null);
        return enrich(alertMapper.toDTO(alert), series);
    }

    @Transactional
    public void updateStatus(UUID alertId, UUID tenantId, AlertStatus status) {
        Alert alert;
        if (TenantContext.getExternalId() != null) {
            alert = alertRepository.findByIdAndTenantIdAndConnectorIdAndExternalId(
                    alertId, tenantId, TenantContext.getConnectorId(), TenantContext.getExternalId())
                    .orElseThrow(() -> new AlertNotFoundException(alertId.toString()));
        } else {
            alert = alertRepository.findByIdAndTenantId(alertId, tenantId)
                    .orElseThrow(() -> new AlertNotFoundException(alertId.toString()));
        }
        alert.setStatus(status);
        alertRepository.save(alert);
        log.info("Alert {} status updated to {} for tenant {}", alertId, status, tenantId);
    }

    private AlertDTO enrich(AlertDTO dto, Series series) {
        if (series == null) {
            dto.setSeriesName("Series #" + dto.getSeriesId());
            return dto;
        }
        dto.setSeriesGroupKey(series.getGroupKey());
        dto.setSeriesGroupLabel(series.getGroupLabel());
        String name = series.getGroupKey();
        if (series.getGroupLabel() != null && !series.getGroupLabel().isBlank()) {
            name += " · " + series.getGroupLabel();
        }
        dto.setSeriesName(name);
        return dto;
    }
}
