package com.anomaly.detection.engine.checks;

import com.anomaly.detection.series.entity.Anomaly;
import com.anomaly.detection.series.entity.Series;
import com.anomaly.detection.series.enums.AnomalyType;
import com.anomaly.detection.series.enums.Severity;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

@Component
public class MissingDocumentCheck implements DetectionCheck {

    @Override
    public String name() {
        return "MISSING";
    }

    @Override
    public Category category() {
        return Category.SERIES_PERIOD;
    }

    public Optional<Anomaly> evaluate(Series series, LocalDate today, UUID tenantId) {
        LocalDate lastReceipt = mostRecentReceipt(series);
        Integer medianGapDays = series.getMedianGapDays();
        if (lastReceipt == null || medianGapDays == null || medianGapDays <= 0) {
            return Optional.empty();
        }

        int toleranceDays = series.getToleranceDays() != null ? series.getToleranceDays() : medianGapDays * 2;
        LocalDate nextExpected = lastReceipt.plusDays(medianGapDays);
        LocalDate deadline = nextExpected.plusDays(toleranceDays);
        if (!today.isAfter(deadline)) {
            return Optional.empty();
        }

        Anomaly anomaly = new Anomaly();
        anomaly.setTenantId(tenantId);
        anomaly.setSeriesId(series.getId());
        anomaly.setAnomalyType(AnomalyType.MISSING);
        anomaly.setScore(100.0);
        anomaly.setSeverity(Severity.CRITIQUE);
        anomaly.setReferenceMu(series.getMu());
        anomaly.setExplanation("Facture manquante : attendue vers le " + nextExpected
                + " (dernier reçu le " + lastReceipt + ", délai habituel " + medianGapDays + "j)");
        return Optional.of(anomaly);
    }

    private LocalDate mostRecentReceipt(Series series) {
        if (series.getLastReceivedDate() != null) {
            return series.getLastReceivedDate();
        }
        if (series.getLastValidatedDate() != null) {
            return series.getLastValidatedDate();
        }
        return series.getLastDate();
    }
}
