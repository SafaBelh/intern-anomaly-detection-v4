package com.anomaly.detection.auth.web;

import com.anomaly.detection.auth.dto.LoginRequest;
import com.anomaly.detection.auth.dto.LoginResponseDTO;
import com.anomaly.detection.auth.dto.TokenResponse;
import com.anomaly.detection.tenant.entity.Tenant;
import com.anomaly.detection.tenant.repository.TenantRepository;
import com.anomaly.detection.security.JwtService;
import com.anomaly.detection.auth.AuthService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthService authService;
    private final JwtService jwtService;
    private final TenantRepository tenantRepository;

    @Value("${app.security.jwt.expiration:3600000}")
    private Long jwtExpirationMs;

    public AuthController(AuthService authService, JwtService jwtService, TenantRepository tenantRepository) {
        this.authService = authService;
        this.jwtService = jwtService;
        this.tenantRepository = tenantRepository;
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponseDTO> loginUser(@Valid @RequestBody LoginRequest request) {
        LoginResponseDTO response = authService.login(request.username(), request.password());
        return ResponseEntity.ok(response);
    }

    @PreAuthorize("isAuthenticated()")
    @PostMapping("/refresh")
    public ResponseEntity<TokenResponse> refresh() {
        String currentUsername = org.springframework.security.core.context.SecurityContextHolder.getContext()
            .getAuthentication().getName();
        Tenant tenant = tenantRepository.findByUsername(currentUsername)
            .orElseThrow(() -> new RuntimeException("Utilisateur introuvable."));
        String newToken = jwtService.generateToken(
            tenant.getId(),
            tenant.getUsername(),
            Map.of("roles", List.of(tenant.getRole().name())));
        return ResponseEntity.ok(new TokenResponse(newToken, "Bearer", String.valueOf(jwtExpirationMs / 1000)));
    }
}
