package com.anomaly.detection.engine.checks;

import com.anomaly.detection.document.entity.Document;
import com.anomaly.detection.document.enums.DocumentStatus;
import com.anomaly.detection.series.entity.Anomaly;
import com.anomaly.detection.series.entity.Series;
import com.anomaly.detection.series.enums.AnomalyType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static com.anomaly.detection.support.DocumentBuilder.aDocument;
import static com.anomaly.detection.support.SeriesBuilder.aSeries;
import static com.anomaly.detection.support.TenantFixtures.TENANT_A;
import static org.assertj.core.api.Assertions.assertThat;

// RhythmCheck is now pure/in-memory: it dedups against a caller-supplied set of already-anomalous
// document ids and marks flagged docs' status in memory (the caller batch-persists). No repository
// interaction, so no mocks are needed.
class RhythmCheckTest {
    private RhythmCheck check;
    private Series series;

    @BeforeEach void setUp() {
        check = new RhythmCheck();
        series = aSeries().medianGapDays(30).toleranceDays(10).build();
    }

    @Nested
    @DisplayName("arrival rhythm")
    class ArrivalRhythm {
        @Test void documentFiveDaysLaterIsCriticalRhythmAnomaly() {
            Document first = aDocument().date(LocalDate.of(2026, 1, 1)).build();
            Document early = aDocument().date(LocalDate.of(2026, 1, 6)).sourceKey("ERP-2").build();
            List<Anomaly> result = check.evaluate(series, List.of(first, early), TENANT_A, Set.of());
            assertThat(result).singleElement().satisfies(a -> {
                assertThat(a.getAnomalyType()).isEqualTo(AnomalyType.RHYTHM_EXTRA);
                assertThat(a.getScore()).isEqualTo(90.0);
            });
            // Flagged in memory; the caller persists it.
            assertThat(early.getStatus()).isEqualTo(DocumentStatus.ANOMALY);
        }
        @Test void documentOnExpectedRhythmHasNoAnomaly() {
            List<Document> docs = List.of(aDocument().date(LocalDate.of(2026, 1, 1)).build(), aDocument().date(LocalDate.of(2026, 1, 31)).build());
            assertThat(check.evaluate(series, docs, TENANT_A, Set.of())).isEmpty();
        }
        @Test void exactDuplicateIsLeftForDeduplication() {
            Document first = aDocument().date(LocalDate.of(2026, 1, 1)).amount(1000).groupKey("A").build();
            Document duplicate = aDocument().date(LocalDate.of(2026, 1, 1)).amount(1000).groupKey("A").build();
            assertThat(check.evaluate(series, List.of(first, duplicate), TENANT_A, Set.of())).isEmpty();
            assertThat(duplicate.getStatus()).isNotEqualTo(DocumentStatus.ANOMALY);
        }
        @Test void firstDocumentHasNoPredecessorAnomaly() {
            assertThat(check.evaluate(series, List.of(aDocument().build()), TENANT_A, Set.of())).isEmpty();
        }
    }
}
