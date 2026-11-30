package com.anomaly.detection.engine.checks;

public interface DetectionCheck {

    enum Category {
        ROW,
        SERIES_PERIOD
    }

    String name();

    Category category();
}
