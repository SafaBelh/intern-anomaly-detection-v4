package com.anomaly.detection.series.service;

import com.anomaly.detection.config.TenantContext;
import com.anomaly.detection.series.dto.AnomalyDTO;
import com.anomaly.detection.series.entity.Anomaly;
import com.anomaly.detection.document.entity.Document;
import com.anomaly.detection.series.entity.Series;
import com.anomaly.detection.series.enums.AnomalyType;
import com.anomaly.detection.series.enums.Severity;
import com.anomaly.detection.common.exception.AnomalyNotFoundException;
import com.anomaly.detection.series.repository.AnomalyRepository;
import com.anomaly.detection.document.repository.DocumentRepository;
import com.anomaly.detection.series.repository.SeriesRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.*;
import java.util.stream.Collectors;

import static com.anomaly.detection.common.util.NumberUtil.round2;

@Service
public class AnomalyQueryService {

    private final AnomalyRepository anomalyRepository;
    private final DocumentRepository documentRepository;
    private final SeriesRepository seriesRepository;

    public AnomalyQueryService(AnomalyRepository anomalyRepository,
                                DocumentRepository documentRepository,
                                SeriesRepository seriesRepository) {
        this.anomalyRepository = anomalyRepository;
        this.documentRepository = documentRepository;
        this.seriesRepository = seriesRepository;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getDistribution(UUID anomalyId) {
        UUID tenantId = TenantContext.getTenantId();
        Anomaly anomaly = anomalyRepository.findByIdAndTenantId(anomalyId, tenantId)
                .orElseThrow(() -> new AnomalyNotFoundException(anomalyId.toString()));
        Map<String, Object> out = new LinkedHashMap<>();
        if (anomaly.getSeriesId() == null) {
            out.put("median", 0); out.put("mad", 0); out.put("low", 0); out.put("high", 0);
            out.put("points", List.of());
            return out;
        }
        List<Document> invs = documentRepository.findAllByTenantIdAndSeriesId(tenantId, anomaly.getSeriesId())
                .stream().filter(i -> !i.isIgnored() && i.getAmount() != null).toList();
        List<Double> amounts = invs.stream().map(Document::getAmount).sorted().toList();
        double median = medianOf(amounts);
        List<Double> dev = amounts.stream().map(a -> Math.abs(a - median)).sorted().toList();
        double mad = medianOf(dev);
        Series series = seriesRepository.findByIdAndTenantId(anomaly.getSeriesId(), tenantId).orElse(null);
        double tol = series != null && series.getTolerancePct() != null ? series.getTolerancePct() : 10.0;
        double ref = series != null && series.getMu() != null ? series.getMu() : median;
        out.put("median", round2(median));
        out.put("mad", round2(mad));
        out.put("low", round2(ref * (1 - tol / 100)));
        out.put("high", round2(ref * (1 + tol / 100)));
        List<Map<String, Object>> points = new ArrayList<>();
        int i = 0;
        for (Document inv : invs) {
            Map<String, Object> pt = new LinkedHashMap<>();
            pt.put("index", i++);
            pt.put("amount", inv.getAmount());
            pt.put("isAnomaly", inv.getStatus() == com.anomaly.detection.document.enums.DocumentStatus.ANOMALY
                    || inv.getId().equals(anomaly.getDocumentId()));
            points.add(pt);
            if (points.size() >= 500) break;
        }
        out.put("points", points);
        return out;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getAggregate(AnomalyType type, Severity severity) {
        UUID tenantId = TenantContext.getTenantId();
        List<Anomaly> list = anomalyRepository.findAllByTenantId(tenantId).stream()
                .filter(a -> type == null || a.getAnomalyType() == type)
                .filter(a -> severity == null || a.getSeverity() == severity)
                .toList();
        Set<UUID> invIds = list.stream().map(Anomaly::getDocumentId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<UUID, Double> amtById = documentRepository.findAllById(invIds).stream()
                .filter(inv -> inv.getAmount() != null)
                .collect(Collectors.toMap(Document::getId, Document::getAmount, (a, b) -> a));
        double avgScore = list.stream().map(Anomaly::getScore).filter(Objects::nonNull).mapToDouble(Double::doubleValue).average().orElse(0);
        double totalAmount = list.stream().map(Anomaly::getDocumentId).filter(Objects::nonNull)
                .mapToDouble(id -> amtById.getOrDefault(id, 0.0)).sum();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("count", list.size());
        out.put("avgScore", round2(avgScore));
        out.put("totalAmount", round2(totalAmount));
        return out;
    }

    private static double medianOf(List<Double> sorted) {
        if (sorted == null || sorted.isEmpty()) return 0;
        int n = sorted.size();
        return n % 2 == 1 ? sorted.get(n / 2) : (sorted.get(n / 2 - 1) + sorted.get(n / 2)) / 2.0;
    }

    @Transactional(readOnly = true)
    public Map<String, Long> getSummary() {
        UUID tenantId = TenantContext.getTenantId();
        Map<String, Long> summary = new LinkedHashMap<>();
        summary.put("total",     anomalyRepository.countByTenantId(tenantId));
        summary.put("AMOUNT",    anomalyRepository.countByTenantIdAndAnomalyType(tenantId, AnomalyType.AMOUNT));
        summary.put("RHYTHM_EXTRA", anomalyRepository.countByTenantIdAndAnomalyType(tenantId, AnomalyType.RHYTHM_EXTRA));
        summary.put("MISSING",   anomalyRepository.countByTenantIdAndAnomalyType(tenantId, AnomalyType.MISSING));

        summary.put("OK",        anomalyRepository.countByTenantIdAndSeverity(tenantId, Severity.OK));
        summary.put("ALERTE",    anomalyRepository.countByTenantIdAndSeverity(tenantId, Severity.ALERTE));
        summary.put("CRITIQUE",  anomalyRepository.countByTenantIdAndSeverity(tenantId, Severity.CRITIQUE));
        return summary;
    }

    @Transactional(readOnly = true)
    public AnomalyDTO getById(UUID anomalyId) {
        UUID tenantId = TenantContext.getTenantId();
        Anomaly anomaly = anomalyRepository.findByIdAndTenantId(anomalyId, tenantId)
                .orElseThrow(() -> new AnomalyNotFoundException(anomalyId.toString()));
        Document document = anomaly.getDocumentId() != null
                ? documentRepository.findById(anomaly.getDocumentId()).orElse(null)
                : null;
        Series series = anomaly.getSeriesId() != null
                ? seriesRepository.findById(anomaly.getSeriesId()).orElse(null)
                : null;
        return toDTO(anomaly, document, series);
    }

    @Transactional(readOnly = true)
    public Page<AnomalyDTO> getAnomalies(AnomalyType type, Severity severity, Pageable pageable) {
        UUID tenantId = TenantContext.getTenantId();
        Page<Anomaly> anomalies = fetchFiltered(tenantId, type, severity, pageable);
        return enrich(anomalies);
    }

    private Page<Anomaly> fetchFiltered(UUID tenantId, AnomalyType type, Severity severity, Pageable pageable) {
        if (type != null && severity != null) {
            return anomalyRepository.findAllByTenantIdAndAnomalyTypeAndSeverity(tenantId, type, severity, pageable);
        } else if (type != null) {
            return anomalyRepository.findAllByTenantIdAndAnomalyType(tenantId, type, pageable);
        } else if (severity != null) {
            return anomalyRepository.findAllByTenantIdAndSeverity(tenantId, severity, pageable);
        }
        return anomalyRepository.findAllByTenantId(tenantId, pageable);
    }

    private Page<AnomalyDTO> enrich(Page<Anomaly> anomalies) {
        if (anomalies.isEmpty()) return anomalies.map(a -> null);

        Set<UUID> documentIds = anomalies.stream()
                .map(Anomaly::getDocumentId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, Document> documentMap = documentRepository.findAllById(documentIds).stream()
                .collect(Collectors.toMap(Document::getId, i -> i));

        Set<UUID> seriesIds = anomalies.stream()
                .map(Anomaly::getSeriesId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, Series> seriesMap = seriesRepository.findAllById(seriesIds).stream()
                .collect(Collectors.toMap(Series::getId, s -> s));

        return anomalies.map(a -> toDTO(a, documentMap.get(a.getDocumentId()), seriesMap.get(a.getSeriesId())));
    }

    private AnomalyDTO toDTO(Anomaly anomaly, Document document, Series series) {
        AnomalyDTO dto = new AnomalyDTO();
        dto.setId(anomaly.getId());
        dto.setDocumentId(anomaly.getDocumentId());
        dto.setSeriesId(anomaly.getSeriesId());
        dto.setTenantId(anomaly.getTenantId());
        dto.setScore(anomaly.getScore());
        dto.setSeverity(anomaly.getSeverity());
        dto.setAnomalyType(anomaly.getAnomalyType());
        dto.setExplanation(anomaly.getExplanation());
        dto.setReferenceMu(anomaly.getReferenceMu());
        dto.setMaxAcceptable(anomaly.getMaxAcceptable());
        dto.setStatus(anomaly.getStatus());
        dto.setDetectedAt(anomaly.getDetectedAt());

        if (document != null) {
            dto.setDocumentAmount(document.getAmount());
            dto.setDocumentDate(document.getDate() != null ? document.getDate().toString() : null);
            dto.setDocumentGroupKey(document.getGroupKey());
            dto.setRecordType(document.getRecordType() != null ? document.getRecordType().name() : null);
        }

        if (series != null) {
            dto.setPipelineId(series.getPipelineId());
            dto.setSeriesGroupKey(series.getGroupKey());
            dto.setSeriesGroupLabel(series.getGroupLabel());
            String name = series.getGroupKey();
            if (series.getGroupLabel() != null && !series.getGroupLabel().isBlank()) {
                name += " · " + series.getGroupLabel();
            }
            dto.setSeriesName(name);
        }

        return dto;
    }
}
