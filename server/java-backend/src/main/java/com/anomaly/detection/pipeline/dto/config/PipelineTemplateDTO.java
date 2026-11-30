package com.anomaly.detection.pipeline.dto.config;

import com.anomaly.detection.pipeline.enums.PipelineKind;
import lombok.Data;
import java.util.ArrayList;
import java.util.List;

@Data
public class PipelineTemplateDTO {
    private String name;
    private String templateKey;
    private PipelineKind kind;
    private Boolean isCustom = false;
    private Boolean enabled = true;

    private String recordType;

    private List<String> enabledChecks = new ArrayList<>();
    private List<String> tables = new ArrayList<>();
    private List<JoinConfigDTO> joins = new ArrayList<>();
    private List<Condition> conditions = new ArrayList<>();
    private FieldMappingDTO fieldMappings = new FieldMappingDTO();
    private List<ExtraFieldDTO> extraFields = new ArrayList<>();
    private List<String> groupByCols = new ArrayList<>();
    private List<String> budgetAxisCols = new ArrayList<>();

    private java.util.Map<String, String> budgetAxisColumns = new java.util.HashMap<>();

    private String tenantColumn;

    private String sourceKeyColumn;
    private String importStatusColumn;
    private List<String> importStatuses = new ArrayList<>();
    private java.time.LocalDate importStartDate;
    private java.time.LocalDate importEndDate;
    private List<String> provisionalStatuses = new ArrayList<>();
    private List<String> finalStatuses = new ArrayList<>();
    private Double tolerancePct;
    private Integer toleranceDays;

    private ScheduleConfigDTO schedule;

    private String adapterSql;
}
