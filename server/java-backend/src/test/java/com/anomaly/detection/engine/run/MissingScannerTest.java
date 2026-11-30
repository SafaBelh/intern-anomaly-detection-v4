package com.anomaly.detection.engine.run;

import com.anomaly.detection.alert.service.AlertService;
import com.anomaly.detection.engine.checks.MissingDocumentCheck;
import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.series.entity.Series;
import com.anomaly.detection.series.enums.SeriesState;
import com.anomaly.detection.series.repository.AnomalyRepository;
import com.anomaly.detection.series.service.SeriesService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static com.anomaly.detection.support.SeriesBuilder.aSeries;
import static com.anomaly.detection.support.TenantFixtures.PIPELINE_ID;
import static com.anomaly.detection.support.TenantFixtures.TENANT_A;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MissingScannerTest {
    @Mock SeriesService seriesService;
    @Mock MissingDocumentCheck check;
    @Mock AlertService alertService;
    @Mock AnomalyRepository anomalyRepository;
    private MissingScanner scanner;
    private Pipeline pipeline;

    @BeforeEach void setUp() {
        scanner = new MissingScanner(seriesService, check, alertService, anomalyRepository);
        pipeline = new Pipeline();
        pipeline.setId(PIPELINE_ID);
    }

    @Test void learningSeriesIsNotScannedForMissingDocuments() {
        Series learning = aSeries().state(SeriesState.LEARNING).build();
        when(seriesService.getAllEntitiesForPipeline(PIPELINE_ID, TENANT_A)).thenReturn(List.of(learning));
        assertThat(scanner.scan(pipeline, TENANT_A).anomalies()).isZero();
        verify(check, never()).evaluate(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test void dormantSeriesIsNotScannedAsLiveMissing() {
        Series dormant = aSeries().state(SeriesState.DORMANT).build();
        when(seriesService.getAllEntitiesForPipeline(PIPELINE_ID, TENANT_A)).thenReturn(List.of(dormant));
        assertThat(scanner.scan(pipeline, TENANT_A).anomalies()).isZero();
        verify(check, never()).evaluate(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test void inactiveReadySeriesIsNotScanned() {
        Series inactive = aSeries().state(SeriesState.READY).active(false).build();
        when(seriesService.getAllEntitiesForPipeline(PIPELINE_ID, TENANT_A)).thenReturn(List.of(inactive));
        assertThat(scanner.scan(pipeline, TENANT_A).alerts()).isZero();
        verify(check, never()).evaluate(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }
}
