package com.anomaly.detection.config;

import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.io.IOException;
import java.util.UUID;
import com.anomaly.detection.security.JwtService;
import org.springframework.util.AntPathMatcher;

public class TenantFilter implements Filter {

    private static final Logger log = LoggerFactory.getLogger(TenantFilter.class);
    private static final AntPathMatcher pathMatcher = new AntPathMatcher();

    private final JwtService jwtService;

    public TenantFilter(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {

        HttpServletRequest httpReq = (HttpServletRequest) request;
        HttpServletResponse httpResp = (HttpServletResponse) response;

        String path = httpReq.getServletPath();

        if (publicPath(path)) {
            chain.doFilter(request, response);
            return;
        }

        String authHeader = httpReq.getHeader("Authorization");

        if (missingBearer(authHeader)) {
            log.warn("Request to {} missing Bearer token", path);
            httpResp.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Missing or invalid Authorization header");
            return;
        }

        String token = authHeader.substring(7);

        try {
            io.jsonwebtoken.Claims claims = jwtService.validateToken(token);
            String username = claims.getSubject();
            List<org.springframework.security.core.authority.SimpleGrantedAuthority> authorities = authorities(claims);
            applyTenantClaims(httpReq, claims, authorities);

            org.springframework.security.authentication.UsernamePasswordAuthenticationToken auth =
                    new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(username, null, authorities);

            org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(auth);

            log.debug("Tenant resolved and user '{}' authenticated from JWT for {}", username, path);

            doFilterAndClear(request, response, chain);
        } catch (io.jsonwebtoken.ExpiredJwtException e) {
            TenantContext.clear();
            log.warn("JWT expired for {}: {}", path, e.getMessage());
            httpResp.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Token has expired");
        } catch (io.jsonwebtoken.security.SignatureException e) {
            TenantContext.clear();
            log.warn("JWT signature invalid for {}: {}", path, e.getMessage());
            httpResp.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Invalid token signature");
        } catch (io.jsonwebtoken.MalformedJwtException e) {
            TenantContext.clear();
            log.warn("JWT malformed for {}: {}", path, e.getMessage());
            httpResp.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Malformed token structure");
        } catch (Exception e) {
            TenantContext.clear();
            log.warn("JWT validation failed for {}: {}", path, e.getMessage());
            httpResp.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Invalid or expired token");
        }
    }

    private boolean publicPath(String path) {
        return pathMatcher.match("/auth/login", path) || pathMatcher.match("/widgets/**", path);
    }

    private boolean missingBearer(String authHeader) {
        return authHeader == null || !authHeader.startsWith("Bearer ");
    }

    private List<org.springframework.security.core.authority.SimpleGrantedAuthority> authorities(io.jsonwebtoken.Claims claims) {
        List<org.springframework.security.core.authority.SimpleGrantedAuthority> authorities = new java.util.ArrayList<>();
        addRole(authorities, claims.get("role"));
        Object rolesObj = claims.get("roles");
        if (rolesObj instanceof List<?> roles) {
            for (Object r : roles) addRole(authorities, r);
        }
        return authorities;
    }

    private void addRole(List<org.springframework.security.core.authority.SimpleGrantedAuthority> authorities, Object roleObj) {
        if (roleObj instanceof String role) {
            authorities.add(new org.springframework.security.core.authority.SimpleGrantedAuthority(role));
        }
    }

    private void applyTenantClaims(HttpServletRequest httpReq, io.jsonwebtoken.Claims claims,
            List<org.springframework.security.core.authority.SimpleGrantedAuthority> authorities) {
        String tenantIdStr = claims.get("tenant_id", String.class);
        if (tenantIdStr == null) throw new IllegalArgumentException("Tenant ID not found in token");
        TenantContext.setTenantId(UUID.fromString(tenantIdStr));
        if (authorities.stream().anyMatch(a -> "ADMIN".equals(a.getAuthority()))) {
            applyAdminTenantOverride(httpReq);
        } else {
            applyErpSessionClaims(claims);
        }
    }

    private void applyErpSessionClaims(io.jsonwebtoken.Claims claims) {
        String connectorIdStr = claims.get("connector_id", String.class);
        if (connectorIdStr != null) {
            TenantContext.setConnectorId(UUID.fromString(connectorIdStr));
        }
        String externalId = claims.get("external_id", String.class);
        if (externalId != null) {
            TenantContext.setExternalId(externalId);
            TenantContext.setIsErpSession(true);
        }
    }

    private void applyAdminTenantOverride(HttpServletRequest httpReq) {
        String overrideTenantId = httpReq.getHeader("X-Tenant-ID");
        if (overrideTenantId == null || overrideTenantId.isBlank()) return;
        try {
            TenantContext.setTenantId(UUID.fromString(overrideTenantId));
        } catch (IllegalArgumentException _) {
            log.warn("Invalid X-Tenant-ID header: {}", overrideTenantId);
        }
    }

    private void doFilterAndClear(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        try {
            chain.doFilter(request, response);
        } finally {
            TenantContext.clear();
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }
    }
}
