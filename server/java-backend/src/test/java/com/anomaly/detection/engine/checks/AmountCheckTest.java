package com.anomaly.detection.engine.checks;

import com.anomaly.detection.engine.python.DetectRequest;
import com.anomaly.detection.engine.python.DetectResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static com.anomaly.detection.support.PythonPayloadFixtures.amountRequest;
import static org.assertj.core.api.Assertions.assertThat;

class AmountCheckTest {
    private final AmountCheck check = new AmountCheck();

    @Nested
    @DisplayName("amount band and score")
    class AmountBand {
        @Test void amountInsideToleranceHasNoAnomaly() { assertThat(check.score(amountRequest(1000, 10, 1050)).getScore()).isZero(); }
        @Test void amountOnUpperEdgeIsInclusiveOk() { assertThat(check.score(amountRequest(1000, 10, 1100)).getScore()).isZero(); }
        @Test void amountJustAboveToleranceIsFlaggedAlerte() {
            DetectResponse result = check.score(amountRequest(1000, 10, 1101));
            assertThat(result.getScore()).isEqualTo(60.25);
            assertThat(result.getSeverity()).isEqualTo("ALERTE");
        }
        @Test void amountOneBandOverScoresEightyFive() { assertThat(check.score(amountRequest(1000, 10, 1200)).getScore()).isEqualTo(85.0); }
        @Test void farOverAmountIsCappedCritical() {
            DetectResponse result = check.score(amountRequest(1000, 10, 1300));
            assertThat(result.getScore()).isEqualTo(100.0);
            assertThat(result.getSeverity()).isEqualTo("CRITIQUE");
        }
        @Test void amountBelowBandUsesSymmetricScore() {
            DetectResponse result = check.score(amountRequest(1000, 10, 800));
            assertThat(result.getScore()).isEqualTo(85.0);
            assertThat(result.getExplanation()).contains("sous la limite");
        }
        @Test void julyAmountUsesSeasonalMean() {
            DetectRequest request = amountRequest(1000, 10, 3000);
            request.setUseSeasonality(true);
            request.setMonthlyMu(Map.of(7, 1550.0));
            DetectResponse result = check.score(request);
            assertThat(result.getReferenceMu()).isEqualTo(1550.0);
        }
        @Test void zeroMeanCurrentlyReturnsOk() {
            // FINDING #2: BUSINESS_RULES and AM-8 require score 100 for mu=0 and amount>0.
            DetectResponse result = check.score(amountRequest(0, 10, 50));
            assertThat(result.getScore()).isZero();
            assertThat(result.getSeverity()).isEqualTo("OK");
        }
        @Test void customToleranceWidensBand() { assertThat(check.score(amountRequest(1000, 20, 1150)).getScore()).isZero(); }
    }

    @Nested
    @DisplayName("check contract")
    class Contract {
        @Test void amountIsRowCheck() {
            assertThat(check.name()).isEqualTo("AMOUNT");
            assertThat(check.category()).isEqualTo(DetectionCheck.Category.ROW);
        }
    }
}
