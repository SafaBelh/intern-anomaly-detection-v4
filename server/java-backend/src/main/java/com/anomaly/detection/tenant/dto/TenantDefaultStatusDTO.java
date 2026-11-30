package com.anomaly.detection.tenant.dto;

import lombok.Data;
import java.util.ArrayList;
import java.util.List;

@Data
public class TenantDefaultStatusDTO {
    private String statusColumn;
    private List<String> provisional = new ArrayList<>();
    private List<String> finalValues = new ArrayList<>();
}
