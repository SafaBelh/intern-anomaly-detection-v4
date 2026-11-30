package com.anomaly.detection.pipeline.dto;

import com.anomaly.detection.pipeline.dto.config.ScheduleConfigDTO;
import lombok.Data;

import java.time.LocalDate;

@Data
public class PipelineSettingsUpdateRequest {
    private String name;
    private String description;
    private Double tolerancePct;
    private Integer toleranceDays;
    private Double kFactor;
    private ScheduleConfigDTO schedule;
    private LocalDate importStartDate;
    private LocalDate importEndDate;
    private boolean importStartDateDefined;
    private boolean importEndDateDefined;

    public void setImportStartDate(LocalDate importStartDate) {
        this.importStartDate = importStartDate;
        this.importStartDateDefined = true;
    }

    public void setImportEndDate(LocalDate importEndDate) {
        this.importEndDate = importEndDate;
        this.importEndDateDefined = true;
    }

    public LocalDate getImportStartDate() {
        return importStartDate;
    }

    public LocalDate getImportEndDate() {
        return importEndDate;
    }

    public boolean isImportStartDateDefined() {
        return importStartDateDefined;
    }

    public boolean isImportEndDateDefined() {
        return importEndDateDefined;
    }
}
