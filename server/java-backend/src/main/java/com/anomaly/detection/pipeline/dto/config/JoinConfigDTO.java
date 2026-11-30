package com.anomaly.detection.pipeline.dto.config;

import lombok.Data;

@Data
public class JoinConfigDTO {
    private String fromAlias;
    private String toAlias;
    private String condition;
    private String type;

    private String table;
    private String on;

    public String resolveToRef() {
        if (toAlias != null && !toAlias.isBlank()) return toAlias;
        if (table != null && !table.isBlank()) return table;
        return null;
    }

    public String resolveCondition() {
        if (condition != null && !condition.isBlank()) return condition;
        if (on != null && !on.isBlank()) return on;
        return null;
    }
}
