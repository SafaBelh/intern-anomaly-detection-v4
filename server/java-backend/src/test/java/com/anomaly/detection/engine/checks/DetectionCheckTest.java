package com.anomaly.detection.engine.checks;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DetectionCheckTest {
    @Test void enabledChecksGateRegistrySelection() {
        List<DetectionCheck> checks = List.of(new AmountCheck(), new MissingDocumentCheck(), new SeasonalSpikeCheck());
        List<String> enabled = List.of("AMOUNT");
        assertThat(checks.stream().filter(c -> enabled.contains(c.name())).map(DetectionCheck::name)).containsExactly("AMOUNT");
    }

    @Test void checkCategoriesRouteRowsAndSeriesPeriods() {
        assertThat(new AmountCheck().category()).isEqualTo(DetectionCheck.Category.ROW);
        assertThat(new MissingDocumentCheck().category()).isEqualTo(DetectionCheck.Category.SERIES_PERIOD);
        assertThat(new RhythmCheck().category()).isEqualTo(DetectionCheck.Category.SERIES_PERIOD);
        assertThat(new SeasonalSpikeCheck().category()).isEqualTo(DetectionCheck.Category.SERIES_PERIOD);
    }

    @Test void disabledCheckContributesNoSelectedCheck() {
        List<String> enabled = List.of("MISSING");
        assertThat(List.of(new AmountCheck()).stream().filter(c -> enabled.contains(c.name()))).isEmpty();
    }

    @Test void duplicateIsNotImplementedAsDetectionCheck() {
        assertThat(List.of(new AmountCheck(), new MissingDocumentCheck(), new SeasonalSpikeCheck()).stream().map(DetectionCheck::name)).doesNotContain("DUPLICATE");
    }
}
