package com.anomaly.detection.auth;

import com.anomaly.detection.auth.dto.LoginResponseDTO;
import com.anomaly.detection.auth.dto.LoginResponseDTO.UserProfileDTO;
import com.anomaly.detection.tenant.entity.Tenant;
import com.anomaly.detection.tenant.repository.TenantRepository;
import com.anomaly.detection.security.JwtService;
import com.anomaly.detection.common.exception.InvalidCredentialsException;
import com.anomaly.detection.common.exception.AccountDisabledException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class AuthService {

    private final TenantRepository tenantRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    @Value("${app.security.jwt.expiration:3600000}")
    private Long jwtExpirationMs;

    public AuthService(TenantRepository tenantRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService) {
        this.tenantRepository = tenantRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    public LoginResponseDTO login(String username, String password) {
        Tenant tenant = tenantRepository.findByUsername(username)
                .orElseThrow(() -> new InvalidCredentialsException("Aucun compte associé à ce nom d'utilisateur."));

        if (!passwordEncoder.matches(password, tenant.getPasswordHash())) {
            throw new InvalidCredentialsException("Mot de passe incorrect.");
        }

        if (!tenant.isActive()) {
            throw new AccountDisabledException("Ce compte a été désactivé. Contactez votre administrateur.");
        }

        String token = jwtService.generateToken(
                tenant.getId(),
                tenant.getUsername(),
                Map.of("roles", List.of(tenant.getRole().name())));

        return new LoginResponseDTO(
            token,
            "Bearer",
            jwtExpirationMs / 1000,
            new UserProfileDTO(
                tenant.getId(),
                tenant.getName(),
                tenant.getUsername(),
                List.of(tenant.getRole().name()),
                tenant.getColor(),
                buildLogo(tenant.getName())
            )
        );
    }

    private String buildLogo(String name) {
        if (name == null || name.isBlank()) return "?";
        String[] parts = name.trim().split("\\s+");
        StringBuilder logo = new StringBuilder();
        for (String part : parts) {
            if (!part.isBlank()) logo.append(Character.toUpperCase(part.charAt(0)));
            if (logo.length() >= 2) break;
        }
        return logo.isEmpty() ? "?" : logo.toString();
    }
}
