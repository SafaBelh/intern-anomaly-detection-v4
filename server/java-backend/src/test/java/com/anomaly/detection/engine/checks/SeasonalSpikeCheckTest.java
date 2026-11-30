package com.anomaly.detection.engine.checks;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SeasonalSpikeCheckTest {
    private final SeasonalSpikeCheck check = new SeasonalSpikeCheck();

    private List<SeasonalSpikeCheck.Observation> observations(int year, int month, int count, double amountEach) {
        List<SeasonalSpikeCheck.Observation> values = new ArrayList<>();
        for (int i = 0; i < count; i++) values.add(new SeasonalSpikeCheck.Observation(year, month, amountEach));
        return values;
    }

    @Nested
    @DisplayName("same-month history")
    class SameMonthHistory {
        @Test void sixDocumentsSpikeAgainstTwoPriorYears() {
            List<SeasonalSpikeCheck.Observation> values = new ArrayList<>();
            values.addAll(observations(2024, 7, 1, 0));
            values.addAll(observations(2025, 7, 2, 0));
            values.addAll(observations(2026, 7, 6, 0));
            SeasonalSpikeCheck.MonthlySpike july = check.evaluate(values, 2026).get(6);
            assertThat(july.volumeAlert()).isTrue();
            assertThat(july.countZ()).isGreaterThanOrEqualTo(2);
        }
        @Test void fewerThanTwoPriorYearsCannotUseZScore() {
            List<SeasonalSpikeCheck.Observation> values = new ArrayList<>();
            values.addAll(observations(2025, 7, 2, 0));
            values.addAll(observations(2026, 7, 6, 0));
            assertThat(check.evaluate(values, 2026).get(6).volumeAlert()).isFalse();
        }
        @Test void currentCountInHistoricalRangeHasNoAlert() {
            List<SeasonalSpikeCheck.Observation> values = new ArrayList<>();
            values.addAll(observations(2024, 7, 1, 0));
            values.addAll(observations(2025, 7, 2, 0));
            values.addAll(observations(2026, 7, 2, 0));
            SeasonalSpikeCheck.MonthlySpike july = check.evaluate(values, 2026).get(6);
            assertThat(july.volumeAlert()).isFalse();
            assertThat(july.amountAlert()).isFalse();
        }
        @Test void normalCountWithAbnormalAmountIsFlagged() {
            List<SeasonalSpikeCheck.Observation> values = new ArrayList<>();
            values.addAll(observations(2024, 7, 2, 50));
            values.addAll(observations(2025, 7, 2, 60));
            values.addAll(observations(2026, 7, 2, 200));
            SeasonalSpikeCheck.MonthlySpike july = check.evaluate(values, 2026).get(6);
            assertThat(july.volumeAlert()).isFalse();
            assertThat(july.amountAlert()).isTrue();
        }
    }
}
