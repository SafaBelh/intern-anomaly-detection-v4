package com.anomaly.detection.series.service;

import com.anomaly.detection.document.dto.DocumentDTO;
import com.anomaly.detection.engine.python.DetectRequest;
import com.anomaly.detection.engine.python.DetectResponse;
import com.anomaly.detection.series.entity.Anomaly;
import com.anomaly.detection.series.entity.Series;
import com.anomaly.detection.series.mapper.AnomalyMapper;
import com.anomaly.detection.engine.checks.AmountCheck;
import com.anomaly.detection.engine.python.PythonScriptRunner;
import com.anomaly.detection.series.repository.AnomalyRepository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

@Service
public class DetectionService {

    private static final Logger log = LoggerFactory.getLogger(DetectionService.class);

    private static final int DETECT_CHUNK_SIZE = 5000;

    private final PythonScriptRunner pythonRunner;
    private final AnomalyRepository anomalyRepository;
    private final AnomalyMapper anomalyMapper;
    private final ObjectMapper objectMapper;
    private final AmountCheck amountCheck;

    public DetectionService(PythonScriptRunner pythonRunner,
                            AnomalyRepository anomalyRepository,
                            AnomalyMapper anomalyMapper,
                            ObjectMapper objectMapper,
                            AmountCheck amountCheck) {
        this.pythonRunner = pythonRunner;
        this.anomalyRepository = anomalyRepository;
        this.anomalyMapper = anomalyMapper;
        this.objectMapper = objectMapper;
        this.amountCheck = amountCheck;
    }

    public DetectResponse score(DocumentDTO document, Series series) {
        DetectRequest request = buildRequest(document, series);
        DetectResponse response = pythonRunner.detect(request);
        log.debug("Detection: groupKey={} amount={} score={} type={}",
                document.getGroupKey(), document.getAmount(), response.getScore(), response.getAnomalyType());
        return response;
    }

    public java.util.List<DetectResponse> scoreBatch(java.util.List<DetectRequest> requests) {
        if (requests == null || requests.isEmpty()) {
            return java.util.List.of();
        }

        java.util.List<DetectResponse> responses = new java.util.ArrayList<>(requests.size());
        for (int from = 0; from < requests.size(); from += DETECT_CHUNK_SIZE) {
            int to = Math.min(from + DETECT_CHUNK_SIZE, requests.size());
            responses.addAll(pythonRunner.detectBatch(requests.subList(from, to)));
        }
        if (pythonRunner.isEngineRequired()) {
            return responses;
        }

        boolean allZero = responses.isEmpty()
                || responses.stream().allMatch(r -> r == null || r.getScore() == 0);
        if (allZero) {
            java.util.List<DetectResponse> javaScored = requests.stream().map(amountCheck::score).toList();
            if (javaScored.stream().anyMatch(r -> r.getScore() > 0)) {
                log.info("Python detection returned no anomalies — Java amount-bound fallback flagged {} of {}",
                        javaScored.stream().filter(r -> r.getScore() > 0).count(), requests.size());
                return javaScored;
            }
        }
        return responses;
    }

    @Transactional
    public Anomaly scoreAndSave(DocumentDTO document, Series series,
                                 UUID documentId, UUID tenantId, boolean isDuplicate) {

        if (series == null || !Boolean.TRUE.equals(series.getActive())) {
            log.warn("Skipping detection for Document {} — series {} is inactive or null",
                    documentId, series != null ? series.getId() : "null");
            return null;
        }

        DetectResponse response = score(document, series);

        Anomaly anomaly = anomalyMapper.toEntity(response);
        anomaly.setTenantId(tenantId);
        anomaly.setDocumentId(documentId);
        anomaly.setSeriesId(series.getId());

        Anomaly saved = anomalyRepository.save(anomaly);
        log.debug("Anomaly saved: id={} score={} severity={}", saved.getId(), saved.getScore(), saved.getSeverity());
        return saved;
    }

    public DetectRequest buildRequest(DocumentDTO document, Series series) {
        DetectRequest req = new DetectRequest();
        req.setAmount(document.getAmount());
        req.setDate(document.getDate().toString());

        req.setMu(series.getMu());
        req.setSigma(series.getSigma());
        req.setTolerancePct(series.getTolerancePct());
        req.setToleranceDays(series.getToleranceDays());
        req.setUseSeasonality(series.getUseSeasonality());
        req.setMedianGapDays(series.getMedianGapDays());
        req.setLastDate(series.getLastDate() != null ? series.getLastDate().toString() : null);

        if (series.getMonthlyMu() != null && series.getUseSeasonality()) {
            try {
                Map<Integer, Double> monthly = objectMapper.readValue(
                        series.getMonthlyMu(), new TypeReference<>() {});
                req.setMonthlyMu(monthly);
            } catch (Exception _) {
                log.warn("Could not deserialize monthly_mu for series {}", series.getId());
            }
        }

        return req;
    }

    @org.springframework.beans.factory.annotation.Value("${detection.alert-score-threshold:60}")
    private double alertThreshold;

    public boolean requiresAlert(double score) {
        return score > alertThreshold;
    }
}
