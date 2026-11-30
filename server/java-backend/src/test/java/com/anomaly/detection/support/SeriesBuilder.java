package com.anomaly.detection.support;

import com.anomaly.detection.series.entity.Series;
import com.anomaly.detection.series.enums.SeriesState;

import java.time.LocalDate;

public final class SeriesBuilder {
    private final Series series = new Series();

    public SeriesBuilder() {
        series.setId(TenantFixtures.SERIES_ID);
        series.setTenantId(TenantFixtures.TENANT_A);
        series.setPipelineId(TenantFixtures.PIPELINE_ID);
        series.setGroupKey("supplier=A");
        series.setGroupCols("[\"supplier\"]");
        series.setN(3);
        series.setMu(1_000.0);
        series.setMedianGapDays(30);
        series.setToleranceDays(10);
        series.setTolerancePct(10.0);
        series.setLastDate(LocalDate.of(2026, 1, 1));
        series.setLastReceivedDate(LocalDate.of(2026, 1, 1));
        series.setState(SeriesState.READY);
        series.setActive(true);
    }

    public static SeriesBuilder aSeries() { return new SeriesBuilder(); }
    public SeriesBuilder state(SeriesState value) { series.setState(value); return this; }
    public SeriesBuilder n(int value) { series.setN(value); return this; }
    public SeriesBuilder mu(double value) { series.setMu(value); return this; }
    public SeriesBuilder medianGapDays(Integer value) { series.setMedianGapDays(value); return this; }
    public SeriesBuilder toleranceDays(Integer value) { series.setToleranceDays(value); return this; }
    public SeriesBuilder lastDate(LocalDate value) { series.setLastDate(value); return this; }
    public SeriesBuilder lastReceivedDate(LocalDate value) { series.setLastReceivedDate(value); return this; }
    public SeriesBuilder active(boolean value) { series.setActive(value); return this; }
    public Series build() { return series; }
}
