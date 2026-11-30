package com.anomaly.detection.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
public class JwtService {

    @Value("${app.security.jwt.secret}")
    private String secret;

    @Value("${app.security.jwt.expiration}")
    private Long expiration;

    @Value("${app.security.jwt.secret-configured:false}")
    private boolean secretConfigured;

    private SecretKey signingKey;

    @jakarta.annotation.PostConstruct
    public void validateSecret() {
        if (!secretConfigured) {
            throw new IllegalStateException("JWT secret is not explicitly configured. Set app.security.jwt.secret-configured=true (or JWT_SECRET_CONFIGURED=true env var) after providing a real secret.");
        }
        if (secret == null || secret.trim().isEmpty()) {
            throw new IllegalStateException("JWT secret must be configured in application.yml or via JWT_SECRET env variable.");
        }
        if (secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("JWT secret must be at least 256 bits (32 bytes) long.");
        }
        if (expiration == null || expiration <= 0) {
            throw new IllegalStateException("JWT expiration must be configured and must be a positive value.");
        }
        signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public String generateToken(UUID tenantId, String username, Map<String, Object> extraClaims) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusMillis(expiration);
        var builder = Jwts.builder()
                .header().add("typ", "JWT").and();

        if (extraClaims != null) {
            builder.claims(extraClaims);
        }

        return builder
                .subject(username)
                .claim("tenant_id", tenantId.toString())
                .claim(Claims.ISSUED_AT, now.getEpochSecond())
                .claim(Claims.EXPIRATION, expiresAt.getEpochSecond())
                .signWith(signingKey)
                .compact();
    }

    public Claims validateToken(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
