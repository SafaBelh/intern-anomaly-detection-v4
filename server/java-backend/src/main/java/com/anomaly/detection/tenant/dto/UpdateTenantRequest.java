package com.anomaly.detection.tenant.dto;

public record UpdateTenantRequest(
    String name,
    Boolean active,
    String color,
    Boolean automationEnabled
) {}
