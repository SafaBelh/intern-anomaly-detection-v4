package com.anomaly.detection.budget.service.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class FiscalPeriodResolverTest {
    private final FiscalPeriodResolver resolver = new FiscalPeriodResolver();

    @Nested
    @DisplayName("fiscal boundaries")
    class FiscalBoundaries {
        @Test void januaryStartUsesCalendarYear() {
            FiscalPeriodResolver.FiscalPeriod result = resolver.resolve(1, LocalDate.of(2026, 7, 10));
            assertThat(result.start()).isEqualTo(LocalDate.of(2026, 1, 1));
            assertThat(result.endExclusive()).isEqualTo(LocalDate.of(2027, 1, 1));
            assertThat(result.fiscalYear()).isEqualTo(2026);
        }

        @Test void aprilStartBucketsJanuaryIntoPreviousFiscalYear() {
            FiscalPeriodResolver.FiscalPeriod result = resolver.resolve(4, LocalDate.of(2026, 1, 15));
            assertThat(result.start()).isEqualTo(LocalDate.of(2025, 4, 1));
            assertThat(result.fiscalYear()).isEqualTo(2025);
        }

        @Test void firstAndLastDaysMapToCorrectFiscalYear() {
            assertThat(resolver.resolve(4, LocalDate.of(2026, 4, 1)).fiscalYear()).isEqualTo(2026);
            assertThat(resolver.resolve(4, LocalDate.of(2027, 3, 31)).fiscalYear()).isEqualTo(2026);
        }
    }
}
