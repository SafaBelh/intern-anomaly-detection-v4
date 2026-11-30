package com.anomaly.detection.security;

import com.anomaly.detection.connector.entity.ErpConnector;
import com.anomaly.detection.connector.repository.ErpConnectorRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collection;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.anomaly.detection.common.util.StringUtil.firstNonBlank;

@Service
public class WidgetTokenService {

    public static final String WIDGET_AUDIENCE = "anomalyiq-widgets";

    private final ErpConnectorRepository connectorRepository;
    private final ObjectMapper objectMapper;
    private final long maxLifetimeMinutes;

    public WidgetTokenService(ErpConnectorRepository connectorRepository,
                              ObjectMapper objectMapper,
                              @Value("${app.security.widget.token-max-lifetime-minutes:10}") long maxLifetimeMinutes) {
        this.connectorRepository = connectorRepository;
        this.objectMapper = objectMapper;
        this.maxLifetimeMinutes = maxLifetimeMinutes;
    }

    public record WidgetAuth(UUID connectorId, String externalId, Set<String> scopes) {
        public boolean hasScope(String scope) { return scopes != null && scopes.contains(scope); }
    }

    public WidgetAuth verify(String authorizationHeader) {
        String token = bearer(authorizationHeader);
        if (token == null) throw unauthorized("Missing bearer token");

        String issuer = unverifiedIssuer(token);
        if (issuer == null || issuer.isBlank()) throw unauthorized("Token issuer is required");

        ErpConnector erp = resolveByIssuer(issuer);
        if (erp == null || erp.getPublicKey() == null || erp.getPublicKey().isBlank())
            throw unauthorized("Unknown or unconfigured ERP issuer");

        PublicKey key;
        try {
            key = parsePublicKey(erp.getPublicKey());
        } catch (Exception _) {
            throw unauthorized("The ERP public key is not a valid PEM");
        }

        Claims claims;
        try {
            claims = Jwts.parser()
                    .verifyWith(key)
                    .requireAudience(WIDGET_AUDIENCE)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (Exception _) {
            throw unauthorized("Invalid or expired widget token");
        }
        validateLifetime(claims);

        String externalId = firstNonBlank(asString(claims.get("externalId")), asString(claims.get("tenantId")));
        if (externalId == null || externalId.isBlank())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Token is missing externalId");

        return new WidgetAuth(erp.getId(), externalId, extractScopes(claims.get("scope")));
    }

    public void requireScope(WidgetAuth auth, String scope) {
        if (!auth.hasScope(scope))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Missing required scope: " + scope);
    }

    private String asString(Object value) {
        return value != null ? value.toString() : null;
    }

    private String bearer(String header) {
        if (header == null) return null;
        String h = header.trim();
        return h.regionMatches(true, 0, "Bearer ", 0, 7) ? h.substring(7).trim() : null;
    }

    private void validateLifetime(Claims claims) {
        if (claims.getExpiration() == null) throw unauthorized("Token must have an expiry");
        Instant maxExpiry = Instant.now().plus(maxLifetimeMinutes, ChronoUnit.MINUTES);
        if (claims.getExpiration().toInstant().isAfter(maxExpiry)) {
            throw unauthorized("Token lifetime exceeds the allowed maximum");
        }
    }

    private String unverifiedIssuer(String token) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length < 2) return null;
            String json = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
            Map<String, Object> payload = objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {});
            return asString(payload.get("iss"));
        } catch (Exception _) {
            return null;
        }
    }

    private ErpConnector resolveByIssuer(String issuer) {
        for (ErpConnector erp : connectorRepository.findAll()) {
            if (issuer.equals(configuredIssuer(erp)) || issuer.equals(slugify(erp.getName())))
                return erp;
        }
        return null;
    }

    static String slugify(String name) {
        if (name == null) return "erp";
        String lower = name.trim().toLowerCase(Locale.ROOT);
        StringBuilder out = new StringBuilder(lower.length());
        boolean pendingSeparator = false;
        for (int i = 0; i < lower.length(); i++) {
            char ch = lower.charAt(i);
            if ((ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9')) {
                if (pendingSeparator && !out.isEmpty()) out.append('_');
                out.append(ch);
                pendingSeparator = false;
            } else {
                pendingSeparator = true;
            }
        }
        String s = out.toString();
        return s.isBlank() ? "erp" : s;
    }

    private String configuredIssuer(ErpConnector erp) {
        try {
            if (erp.getAuthConfigJson() != null) {
                Map<String, Object> cfg = objectMapper.readValue(erp.getAuthConfigJson(), new TypeReference<Map<String, Object>>() {});
                Object issuer = cfg.get("issuer");
                return issuer == null ? null : String.valueOf(issuer);
            }
        } catch (Exception _) { /* malformed auth config JSON; fall back to null issuer */ }
        return null;
    }

    private PublicKey parsePublicKey(String pem) throws java.security.GeneralSecurityException {
        String body = pem.replace("-----BEGIN PUBLIC KEY-----", "")
                .replace("-----END PUBLIC KEY-----", "")
                .replaceAll("\\s", "");
        byte[] der = Base64.getDecoder().decode(body);
        return KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
    }

    private Set<String> extractScopes(Object scope) {
        if (scope == null) return Set.of();
        if (scope instanceof Collection<?> collection) {
            Set<String> out = new HashSet<>();
            for (Object o : collection) if (o != null) out.add(String.valueOf(o));
            return out;
        }
        return new HashSet<>(Arrays.asList(String.valueOf(scope).trim().split("\\s+")));
    }

    private static ResponseStatusException unauthorized(String message) {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, message);
    }
}
