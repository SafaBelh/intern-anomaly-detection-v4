package com.anomaly.detection.engine.run;

import com.anomaly.detection.series.entity.Anomaly;
import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.series.entity.Series;
import com.anomaly.detection.series.enums.SeriesState;
import com.anomaly.detection.engine.checks.MissingDocumentCheck;
import com.anomaly.detection.series.repository.AnomalyRepository;
import com.anomaly.detection.alert.service.AlertService;
import com.anomaly.detection.series.service.SeriesService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
public class MissingScanner {

    private static final Logger log = LoggerFactory.getLogger(MissingScanner.class);

    private final SeriesService seriesService;
    private final MissingDocumentCheck missingDocumentCheck;
    private final AlertService alertService;
    private final AnomalyRepository anomalyRepository;

    public MissingScanner(SeriesService seriesService,
                          MissingDocumentCheck missingDocumentCheck,
                          AlertService alertService,
                          AnomalyRepository anomalyRepository) {
        this.seriesService = seriesService;
        this.missingDocumentCheck = missingDocumentCheck;
        this.alertService = alertService;
        this.anomalyRepository = anomalyRepository;
    }

    public Result scan(Pipeline pipeline, UUID tenantId) {
        List<Series> allSeries = seriesService.getAllEntitiesForPipeline(pipeline.getId(), tenantId);
        LocalDate today = LocalDate.now(ZoneId.systemDefault());
        int anomalies = 0;
        int alerts = 0;

        for (Series s : allSeries) {

            if (s.getState() != SeriesState.READY || Boolean.FALSE.equals(s.getActive())) {
                continue;
            }
            Optional<Anomaly> overdue = missingDocumentCheck.evaluate(s, today, tenantId);

            if (!overdue.isEmpty() && !alertService.hasPendingMissingAlert(s.getId(), tenantId)) {
                Anomaly missingAnomaly = overdue.get();
                anomalyRepository.save(missingAnomaly);
                alertService.createIfNeeded(missingAnomaly, null, 0.0, tenantId, pipeline.getId());
                anomalies++;
                alerts++;
                log.info("Missing Document detected for series {}: {}", s.getGroupKey(), missingAnomaly.getExplanation());
            }
        }

        return new Result(anomalies, alerts);
    }

    public record Result(int anomalies, int alerts) {}
}
