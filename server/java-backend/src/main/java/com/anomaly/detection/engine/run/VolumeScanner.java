package com.anomaly.detection.engine.run;

import com.anomaly.detection.series.entity.Anomaly;
import com.anomaly.detection.document.entity.Document;
import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.series.entity.Series;
import com.anomaly.detection.series.enums.AnomalyType;
import com.anomaly.detection.series.enums.SeriesState;
import com.anomaly.detection.series.enums.Severity;
import com.anomaly.detection.engine.checks.SeasonalSpikeCheck;
import com.anomaly.detection.series.repository.AnomalyRepository;
import com.anomaly.detection.document.repository.DocumentRepository;
import com.anomaly.detection.alert.service.AlertService;
import com.anomaly.detection.series.service.SeriesService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class VolumeScanner {

    private static final Logger log = LoggerFactory.getLogger(VolumeScanner.class);

    private final SeriesService seriesService;
    private final DocumentRepository documentRepository;
    private final SeasonalSpikeCheck seasonalSpikeCheck;
    private final AnomalyRepository anomalyRepository;
    private final AlertService alertService;

    public VolumeScanner(SeriesService seriesService,
                         DocumentRepository documentRepository,
                         SeasonalSpikeCheck seasonalSpikeCheck,
                         AnomalyRepository anomalyRepository,
                         AlertService alertService) {
        this.seriesService = seriesService;
        this.documentRepository = documentRepository;
        this.seasonalSpikeCheck = seasonalSpikeCheck;
        this.anomalyRepository = anomalyRepository;
        this.alertService = alertService;
    }

    public Result scan(Pipeline pipeline, UUID tenantId) {
        List<Series> seriesList = seriesService.getAllEntitiesForPipeline(pipeline.getId(), tenantId);
        if (seriesList.isEmpty()) return new Result(0, 0);

        Map<UUID, List<Document>> documentsBySeries = documentsBySeries(tenantId, pipeline.getId());

        int anomalies = 0;
        int alerts = 0;
        for (Series series : seriesList) {
            Result seriesResult = scanSeries(series, documentsBySeries.get(series.getId()), tenantId, pipeline.getId());
            anomalies += seriesResult.anomalies();
            alerts += seriesResult.alerts();
        }
        log.info("Volume scan for pipeline {}: {} anomalies, {} alerts", pipeline.getId(), anomalies, alerts);
        return new Result(anomalies, alerts);
    }

    private Map<UUID, List<Document>> documentsBySeries(UUID tenantId, UUID pipelineId) {
        Map<UUID, List<Document>> documentsBySeries = new LinkedHashMap<>();
        for (Document document : documentRepository.findAllByTenantIdAndPipelineId(tenantId, pipelineId)) {
            if (document.getSeriesId() == null || document.getDate() == null) continue;
            documentsBySeries.computeIfAbsent(document.getSeriesId(), k -> new ArrayList<>()).add(document);
        }
        return documentsBySeries;
    }

    private Result scanSeries(Series series, List<Document> documents, UUID tenantId, UUID pipelineId) {
        if (series.getState() == SeriesState.DORMANT || Boolean.FALSE.equals(series.getActive())
                || documents == null || documents.isEmpty()) return new Result(0, 0);
        List<SeasonalSpikeCheck.Observation> observations = observations(documents);
        int anomalies = 0;
        int alerts = 0;
        for (SeasonalSpikeCheck.MonthlySpike spike : seasonalSpikeCheck.evaluate(observations, latestYear(observations))) {
            if (!spike.volumeAlert() && !spike.amountAlert()) continue;
            Anomaly anomaly = anomalyRepository.save(anomaly(series, tenantId, spike));
            anomalies++;
            if (alertService.createIfNeeded(anomaly, null, spike.currentAmount(), tenantId, pipelineId).isPresent()) alerts++;
        }
        return new Result(anomalies, alerts);
    }

    private List<SeasonalSpikeCheck.Observation> observations(List<Document> documents) {
        return documents.stream()
                .map(d -> new SeasonalSpikeCheck.Observation(
                        d.getDate().getYear(),
                        d.getDate().getMonthValue(),
                        d.getAmount() != null ? d.getAmount() : 0.0))
                .toList();
    }

    private int latestYear(List<SeasonalSpikeCheck.Observation> observations) {
        int latestYear = 0;
        for (SeasonalSpikeCheck.Observation observation : observations) {
            if (observation.year() != null && observation.year() > latestYear) latestYear = observation.year();
        }
        return latestYear;
    }

    private Anomaly anomaly(Series series, UUID tenantId, SeasonalSpikeCheck.MonthlySpike spike) {
        double z = Math.max(spike.volumeAlert() ? spike.countZ() : 0, spike.amountAlert() ? spike.amountZ() : 0);
        double score = Math.min(100.0, 60.0 + Math.max(0, z - 2.0) * 12.0);
        Anomaly anomaly = new Anomaly();
        anomaly.setTenantId(tenantId);
        anomaly.setSeriesId(series.getId());
        anomaly.setAnomalyType(AnomalyType.VOLUME_SPIKE);
        anomaly.setScore(Math.round(score * 10.0) / 10.0);
        anomaly.setSeverity(z >= 4.0 ? Severity.CRITIQUE : Severity.ALERTE);
        anomaly.setReferenceMu(spike.historicalAmount());
        anomaly.setMaxAcceptable(spike.historicalAmount() * 1.75);
        anomaly.setExplanation(explanation(series, spike));
        return anomaly;
    }

    private String explanation(Series series, SeasonalSpikeCheck.MonthlySpike spike) {
        String identity = series.getGroupLabel() != null && !series.getGroupLabel().isBlank()
                ? series.getGroupLabel() : series.getGroupKey();
        return identity + " — " + spike.month() + ": "
                + (spike.volumeAlert() ? "volume x" + spike.countRatio() + " (z=" + spike.countZ() + ") " : "")
                + (spike.amountAlert() ? "montant x" + spike.amountRatio() + " (z=" + spike.amountZ() + ")" : "");
    }

    public record Result(int anomalies, int alerts) {}
}
