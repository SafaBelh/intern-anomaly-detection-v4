package com.anomaly.detection.tenant.dto;

import com.anomaly.detection.auth.enums.Role;
import lombok.Data;

import java.time.Instant;
import java.util.UUID;

@Data
public class TenantResponseDTO {
    private UUID id;
    private String name;
    private String username;
    private String email;
    private boolean active;
    private String color;
    private Role role;
    private Instant createdAt;
}
