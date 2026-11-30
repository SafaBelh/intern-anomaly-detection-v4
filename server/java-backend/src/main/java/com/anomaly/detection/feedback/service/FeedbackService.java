package com.anomaly.detection.feedback.service;
import com.anomaly.detection.feedback.repository.FeedbackRepository;
import java.time.ZoneId;
import com.anomaly.detection.alert.repository.AlertRepository;
import com.anomaly.detection.feedback.dto.FeedbackDTO;

import com.anomaly.detection.config.TenantContext;
import com.anomaly.detection.alert.entity.Alert;
import com.anomaly.detection.series.entity.Anomaly;
import com.anomaly.detection.feedback.entity.Feedback;
import com.anomaly.detection.series.entity.Series;
import com.anomaly.detection.alert.enums.AlertStatus;
import com.anomaly.detection.series.enums.AnomalyType;
import com.anomaly.detection.series.enums.AnomalyStatus;
import com.anomaly.detection.document.enums.DocumentStatus;
import com.anomaly.detection.common.exception.AnomalyNotFoundException;
import com.anomaly.detection.common.exception.AlertNotFoundException;
import com.anomaly.detection.common.exception.ConflictException;
import com.anomaly.detection.common.exception.SeriesNotFoundException;
import com.anomaly.detection.feedback.mapper.FeedbackMapper;
import com.anomaly.detection.series.repository.AnomalyRepository;
import com.anomaly.detection.document.repository.DocumentRepository;
import com.anomaly.detection.series.repository.SeriesRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class FeedbackService {

    private static final Logger log = LoggerFactory.getLogger(FeedbackService.class);

    private final AlertRepository alertRepository;
    private final SeriesRepository seriesRepository;
    private final DocumentRepository documentRepository;
    private final FeedbackRepository feedbackRepository;
    private final AnomalyRepository anomalyRepository;
    private final FeedbackMapper feedbackMapper;

    private static final class ToleranceChange {
        final double oldTolerancePct;
        final int oldToleranceDays;
        double newTolerancePct;
        int newToleranceDays;

        ToleranceChange(Series series) {
            this.oldTolerancePct = series.getTolerancePct();
            this.oldToleranceDays = series.getToleranceDays();
            this.newTolerancePct = oldTolerancePct;
            this.newToleranceDays = oldToleranceDays;
        }
    }

    public FeedbackService(AlertRepository alertRepository,
                           SeriesRepository seriesRepository,
                           DocumentRepository documentRepository,
                           FeedbackRepository feedbackRepository,
                           AnomalyRepository anomalyRepository,
                           FeedbackMapper feedbackMapper) {
        this.alertRepository = alertRepository;
        this.seriesRepository = seriesRepository;
        this.documentRepository = documentRepository;
        this.feedbackRepository = feedbackRepository;
        this.anomalyRepository = anomalyRepository;
        this.feedbackMapper = feedbackMapper;
    }

    @Transactional
    public FeedbackDTO process(UUID alertId, AlertStatus decision, String comment) {
        UUID tenantId = TenantContext.getTenantId();
        Alert alert = pendingAlert(alertId, tenantId);
        markAnomalyTreated(alert, alertId, tenantId);

        Series series = seriesRepository.findByIdAndTenantId(alert.getSeriesId(), tenantId)
                .orElseThrow(() -> new SeriesNotFoundException(alert.getSeriesId().toString()));
        ToleranceChange tolerance = applyDecision(alert, series, decision);

        seriesRepository.save(series);

        alert.setStatus(decision);
        alertRepository.save(alert);
        Feedback saved = feedbackRepository.save(feedback(tenantId, alertId, alert, series, decision, comment, tolerance));

        return feedbackMapper.toDTO(saved);
    }

    @Transactional
    public FeedbackDTO processAnomaly(UUID anomalyId, AlertStatus decision, String comment) {
        UUID tenantId = TenantContext.getTenantId();
        Anomaly anomaly = anomalyRepository.findByIdAndTenantId(anomalyId, tenantId)
                .orElseThrow(() -> new AnomalyNotFoundException(anomalyId.toString()));
        Alert alert = alertRepository.findFirstByTenantIdAndAnomalyIdAndStatusOrderByCreatedAtDesc(
                        tenantId, anomalyId, AlertStatus.PENDING)
                .or(() -> pendingAlertForAnomalyDocument(tenantId, anomaly))
                .orElseThrow(() -> new AlertNotFoundException("pending alert for anomaly " + anomalyId));
        return process(alert.getId(), decision, comment);
    }

    private Optional<Alert> pendingAlertForAnomalyDocument(UUID tenantId, Anomaly anomaly) {
        if (anomaly.getDocumentId() == null || anomaly.getAnomalyType() == null) return Optional.empty();
        return alertRepository.findFirstByTenantIdAndDocumentIdAndAnomalyTypeAndStatusOrderByCreatedAtDesc(
                tenantId, anomaly.getDocumentId(), anomaly.getAnomalyType(), AlertStatus.PENDING);
    }

    private Alert pendingAlert(UUID alertId, UUID tenantId) {
        Alert alert = alertRepository.findByIdAndTenantId(alertId, tenantId)
                .orElseThrow(() -> new AlertNotFoundException(alertId.toString()));
        if (alert.getStatus() != AlertStatus.PENDING) {
            throw new IllegalStateException("Alert already processed: " + alert.getStatus());
        }
        return alert;
    }

    private void markAnomalyTreated(Alert alert, UUID alertId, UUID tenantId) {
        UUID anomalyId = alert.getAnomalyId();
        if (anomalyId == null && alert.getAnomaly() != null) anomalyId = alert.getAnomaly().getId();
        if (anomalyId != null) {
            anomalyRepository.findById(anomalyId).ifPresent(this::markAnomalyTreated);
        } else {
            markFallbackAnomaly(alert, alertId, tenantId);
        }
    }

    private void markAnomalyTreated(Anomaly anomaly) {
        anomaly.setStatus(AnomalyStatus.TREATED);
        anomalyRepository.save(anomaly);
    }

    private void markFallbackAnomaly(Alert alert, UUID alertId, UUID tenantId) {
        if (alert.getDocumentId() == null) {
            log.warn("No anomaly ID found for alert {} and fallback resolution failed", alertId);
            return;
        }
        List<Anomaly> candidates = anomalyRepository.findAllByTenantIdAndDocumentId(tenantId, alert.getDocumentId());
        for (Anomaly candidate : candidates) {
            if (candidate.getAnomalyType() == alert.getAnomalyType()) {
                markAnomalyTreated(candidate);
                log.info("Resolved anomaly {} via fallback lookup for alert {}", candidate.getId(), alertId);
                return;
            }
        }
        log.warn("No anomaly ID found for alert {} and fallback resolution failed", alertId);
    }

    private ToleranceChange applyDecision(Alert alert, Series series, AlertStatus decision) {
        ToleranceChange tolerance = new ToleranceChange(series);
        if (alert.getAnomalyType() == AnomalyType.MISSING) {
            applyMissingDecision(alert, series, decision, tolerance);
        } else {
            applyAmountDecision(alert, series, decision, tolerance);
        }
        return tolerance;
    }

    private void applyMissingDecision(Alert alert, Series series, AlertStatus decision, ToleranceChange tolerance) {
        if (decision != AlertStatus.REJECTED) return;
        if (alert.getExpectedDate() == null) {
            throw new ConflictException("Impossible d'ajuster la tolérance pour une alerte MISSING sans date attendue.");
        }
        int actualDelay = (int) java.time.temporal.ChronoUnit.DAYS.between(
                alert.getExpectedDate(), java.time.LocalDate.now(ZoneId.systemDefault()));
        tolerance.newToleranceDays = Math.max(actualDelay, tolerance.oldToleranceDays);
        series.setToleranceDays(tolerance.newToleranceDays);
        logToleranceDays(series, tolerance, actualDelay);
    }

    private void logToleranceDays(Series series, ToleranceChange tolerance, int actualDelay) {
        if (tolerance.newToleranceDays != tolerance.oldToleranceDays) {
            log.info("Widened tolerance_days for series {}: {} → {} (actualDelay={})",
                    series.getId(), tolerance.oldToleranceDays, tolerance.newToleranceDays, actualDelay);
        } else {
            log.debug("Tolerance_days unchanged for series {} (actualDelay {} <= current {})",
                    series.getId(), actualDelay, tolerance.oldToleranceDays);
        }
    }

    private void applyAmountDecision(Alert alert, Series series, AlertStatus decision, ToleranceChange tolerance) {
        if (decision == AlertStatus.REJECTED) {
            applyRejectedAmount(alert, series, tolerance);
        } else if (decision == AlertStatus.CONFIRMED) {
            markDocumentTreated(alert, "CONFIRMED_ANOMALY", "Document {} marked TREATED after CONFIRMED feedback");
        } else if (decision == AlertStatus.IGNORED) {
            markDocumentTreated(alert, "USER_IGNORED", "Document {} marked TREATED after IGNORED feedback");
        }
    }

    private void applyRejectedAmount(Alert alert, Series series, ToleranceChange tolerance) {
        double deviationPct = deviationPct(alert);
        tolerance.newTolerancePct = deviationPct > 0
                ? widenedTolerancePct(deviationPct, tolerance.oldTolerancePct)
                : tolerance.oldTolerancePct * 1.05;
        series.setTolerancePct(tolerance.newTolerancePct);
        logTolerancePct(series, tolerance, deviationPct);
        restoreDocumentActive(alert);
    }

    private double deviationPct(Alert alert) {
        if (alert.getActualAmount() == null || alert.getReferenceMu() == null || alert.getReferenceMu() <= 0) return 0.0;
        return Math.abs((alert.getActualAmount() - alert.getReferenceMu()) / alert.getReferenceMu() * 100.0);
    }

    private double widenedTolerancePct(double deviationPct, double oldTolerancePct) {
        double cappedDeviation = Math.clamp(deviationPct, 0.0, 200.0);
        return cappedDeviation > oldTolerancePct ? cappedDeviation : oldTolerancePct;
    }

    private void logTolerancePct(Series series, ToleranceChange tolerance, double deviationPct) {
        if (tolerance.newTolerancePct != tolerance.oldTolerancePct) {
            log.info("Widened tolerance_pct for series {}: {} → {} (deviation-based)",
                    series.getId(), tolerance.oldTolerancePct, tolerance.newTolerancePct);
        } else {
            log.debug("Tolerance_pct unchanged for series {} (deviation {} <= current {})",
                    series.getId(), deviationPct, tolerance.oldTolerancePct);
        }
    }

    private void restoreDocumentActive(Alert alert) {
        if (alert.getDocumentId() == null) return;
        documentRepository.findById(alert.getDocumentId()).ifPresent(inv -> {
            inv.setStatus(DocumentStatus.ACTIVE);
            inv.setIgnored(false);
            inv.setIgnoreReason(null);
            documentRepository.save(inv);
            log.info("Document {} restored to ACTIVE after REJECTED feedback (False Alarm)", alert.getDocumentId());
        });
    }

    private void markDocumentTreated(Alert alert, String reason, String logMessage) {
        if (alert.getDocumentId() == null) return;
        documentRepository.findById(alert.getDocumentId()).ifPresent(inv -> {
            inv.setStatus(DocumentStatus.TREATED);
            inv.setIgnored(true);
            inv.setIgnoreReason(reason);
            documentRepository.save(inv);
            log.info(logMessage, alert.getDocumentId());
        });
    }

    private Feedback feedback(UUID tenantId, UUID alertId, Alert alert, Series series, AlertStatus decision,
            String comment, ToleranceChange tolerance) {
        Feedback feedback = new Feedback();
        feedback.setTenantId(tenantId);
        feedback.setPipelineId(alert.getPipelineId());
        feedback.setAlertId(alertId);
        feedback.setSeriesId(series.getId());
        feedback.setDecision(decision);
        feedback.setOldTolerancePct(tolerance.oldTolerancePct);
        feedback.setNewTolerancePct(tolerance.newTolerancePct);
        feedback.setOldToleranceDays(tolerance.oldToleranceDays);
        feedback.setNewToleranceDays(tolerance.newToleranceDays);
        feedback.setComment(comment);
        return feedback;
    }

    @Transactional(readOnly = true)
    public Page<FeedbackDTO> getLog(Pageable pageable) {
        return getLog(null, pageable);
    }

    @Transactional(readOnly = true)
    public Page<FeedbackDTO> getLog(UUID pipelineId, Pageable pageable) {
        UUID tenantId = TenantContext.getTenantId();
        Page<Feedback> feedbackPage;
        if (pipelineId != null) {
            feedbackPage = feedbackRepository.findAllByTenantIdAndPipelineIdOrderByCreatedAtDesc(tenantId, pipelineId, pageable);
        } else {
            feedbackPage = feedbackRepository.findAllByTenantIdOrderByCreatedAtDesc(tenantId, pageable);
        }
        return feedbackPage.map(feedbackMapper::toDTO);
    }
}
