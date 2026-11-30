package com.anomaly.detection.tenant.dto;

import com.anomaly.detection.auth.enums.Role;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import java.util.UUID;

@Data
public class TenantDTO {
    private UUID id;

    @NotBlank
    private String name;

    private String email;

    private String username;

    private Role role;

    private boolean active = true;

    private String color;

    private Boolean automationEnabled;
}
