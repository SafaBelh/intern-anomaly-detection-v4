package com.anomaly.detection.pipeline.dto.config;

import com.anomaly.detection.pipeline.enums.PipelineKind;
import lombok.Data;
import java.util.ArrayList;
import java.util.List;

@Data
public class PipelineConfigDTO {

    private String templateKey;
    private PipelineKind kind = PipelineKind.FACTURE;
    private Boolean isCustom = false;
    private String description;

    private String jdbcUrl;
    private String jdbcUsername;
    private String jdbcPassword;

    private String jdbcDriverClassName;

    private List<TableConfigDTO> tables = new ArrayList<>();

    private List<JoinConfigDTO> joins = new ArrayList<>();

    private List<Condition> conditions = new ArrayList<>();

    private String apiEndpoint;
    private String authHeader;
    private String authToken;

    private FieldMappingDTO fieldMapping = new FieldMappingDTO();

    private List<ExtraFieldDTO> extraFields = new ArrayList<>();

    private List<String> groupCols = new ArrayList<>();
    private List<String> groupByCols = new ArrayList<>();

    private List<String> budgetAxisCols = new ArrayList<>();

    private java.util.Map<String, String> budgetAxisColumns = new java.util.HashMap<>();

    private Double tolerancePct;
    private Integer toleranceDays;
    private Double kFactor;

    private String importStatusColumn;
    private List<String> importStatuses = new ArrayList<>();
    private java.time.LocalDate importStartDate;
    private java.time.LocalDate importEndDate;

    private List<String> provisionalStatuses = new ArrayList<>();
    private List<String> finalStatuses = new ArrayList<>();

    public List<String> effectiveImportStatuses() {
        if (importStatuses != null && !importStatuses.isEmpty()) return importStatuses;
        java.util.LinkedHashSet<String> union = new java.util.LinkedHashSet<>();
        if (provisionalStatuses != null) union.addAll(provisionalStatuses);
        if (finalStatuses != null) union.addAll(finalStatuses);
        return new ArrayList<>(union);
    }

    private List<String> enabledChecks = new ArrayList<>();

    private String recordType;

    private String tenantIdColumn;

    private String sourceKeyColumn;
    private String cursorKey;

    private ScheduleConfigDTO schedule = new ScheduleConfigDTO();

    private String csvFilePath;

    private String adapterSql;

    public boolean isMultiTable() {
        return tables != null && tables.size() > 1;
    }

    public boolean isSingleTable() {
        return tables == null || tables.size() <= 1;
    }
}
