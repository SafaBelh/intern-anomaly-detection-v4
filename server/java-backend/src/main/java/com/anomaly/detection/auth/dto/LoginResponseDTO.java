package com.anomaly.detection.auth.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.UUID;

public record LoginResponseDTO(
    @JsonProperty("access_token") String accessToken,
    @JsonProperty("token_type") String tokenType,
    @JsonProperty("expires_in") Long expiresIn,
    @JsonProperty("user") UserProfileDTO user
) {
    public record UserProfileDTO(
        UUID id,
        String name,
        String username,
        List<String> roles,
        String color,
        String logo
    ) {}

}
