package com.anomaly.detection.pipeline.dto.config;

import com.anomaly.detection.pipeline.enums.ScheduleMode;
import lombok.Data;

@Data
public class ScheduleConfigDTO {
    private ScheduleMode mode = ScheduleMode.MANUAL;
    private String cron;
    private Integer intervalMinutes;

    private String freq;

    public ScheduleMode getMode() {
        return mode;
    }

    public String getCron() {
        return cron;
    }

    public void setScheduleMode(String value) {
        if (value == null || value.isBlank()) return;
        try {
            this.mode = ScheduleMode.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException _) { /* unknown schedule mode; keep the current value */ }
    }

    public void setCronExpression(String value) {
        if (value != null && !value.isBlank()) this.cron = value;
    }
}
