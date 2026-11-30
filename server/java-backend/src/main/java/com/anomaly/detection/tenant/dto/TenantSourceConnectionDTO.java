package com.anomaly.detection.tenant.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class TenantSourceConnectionDTO {

    private boolean enabled;

    private String jdbcUrl;
    private String jdbcUsername;

    private String jdbcPassword;

    private boolean hasPassword;
}
