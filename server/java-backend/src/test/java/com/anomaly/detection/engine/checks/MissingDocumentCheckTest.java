package com.anomaly.detection.engine.checks;

import com.anomaly.detection.series.entity.Anomaly;
import com.anomaly.detection.series.entity.Series;
import com.anomaly.detection.series.enums.AnomalyType;
import com.anomaly.detection.series.enums.Severity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Optional;

import static com.anomaly.detection.support.SeriesBuilder.aSeries;
import static com.anomaly.detection.support.TenantFixtures.TENANT_A;
import static org.assertj.core.api.Assertions.assertThat;

class MissingDocumentCheckTest {
    private final MissingDocumentCheck check = new MissingDocumentCheck();

    @Nested
    @DisplayName("missing deadline")
    class Deadline {
        @Test void overdueSeriesProducesCriticalMissingAnomaly() {
            Series series = aSeries().lastReceivedDate(LocalDate.of(2026, 1, 1)).medianGapDays(30).toleranceDays(10).build();
            Optional<Anomaly> result = check.evaluate(series, LocalDate.of(2026, 2, 15), TENANT_A);
            assertThat(result).isPresent();
            assertThat(result.orElseThrow().getAnomalyType()).isEqualTo(AnomalyType.MISSING);
            assertThat(result.orElseThrow().getScore()).isEqualTo(100.0);
            assertThat(result.orElseThrow().getSeverity()).isEqualTo(Severity.CRITIQUE);
        }
        @Test void dateInsideGapAndToleranceHasNoAnomaly() {
            Series series = aSeries().lastReceivedDate(LocalDate.of(2026, 1, 1)).medianGapDays(30).toleranceDays(10).build();
            assertThat(check.evaluate(series, LocalDate.of(2026, 2, 5), TENANT_A)).isEmpty();
        }
        @Test void absentToleranceUsesTwiceMedianGap() {
            Series series = aSeries().lastReceivedDate(LocalDate.of(2026, 1, 1)).medianGapDays(30).toleranceDays(null).build();
            assertThat(check.evaluate(series, LocalDate.of(2026, 3, 31), TENANT_A)).isEmpty();
            assertThat(check.evaluate(series, LocalDate.of(2026, 4, 2), TENANT_A)).isPresent();
        }
        @Test void absentMedianGapCannotPredictMissingDocument() {
            Series series = aSeries().medianGapDays(null).build();
            assertThat(check.evaluate(series, LocalDate.of(2026, 12, 1), TENANT_A)).isEmpty();
        }
    }

    @Test void missingIsSeriesPeriodCheck() {
        assertThat(check.name()).isEqualTo("MISSING");
        assertThat(check.category()).isEqualTo(DetectionCheck.Category.SERIES_PERIOD);
    }
}
