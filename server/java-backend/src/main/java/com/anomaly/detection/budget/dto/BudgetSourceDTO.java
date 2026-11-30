package com.anomaly.detection.budget.dto;
import com.anomaly.detection.pipeline.dto.config.JoinConfigDTO;

import lombok.Data;

@Data
public class BudgetSourceDTO {
    private String table;
    private String allocatedAmountColumn;

    private String dateMode = "NO_DATE";

    private Integer fiscalYearStartMonth = 1;

    private String fiscalSourceMode = "MANUAL";

    private String fiscalTable;
    private String fiscalStartColumn;
    private String fiscalEndColumn;

    private String fiscalTenantColumn;

    private String tenantColumn;
    private String yearColumn;
    private String startDateColumn;
    private String endDateColumn;
    private String dateColumn;
    private String currencyColumn;
    private String labelColumn;

    private java.util.List<JoinConfigDTO> joins = new java.util.ArrayList<>();

    private String adapterSql;
}
