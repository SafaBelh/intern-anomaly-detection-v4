package com.anomaly.detection.budget.service.tenant;

import com.anomaly.detection.auth.enums.Role;
import com.anomaly.detection.budget.dto.BudgetTemplateDTO;
import com.anomaly.detection.config.TenantContext;
import com.anomaly.detection.connector.entity.ErpConnector;
import com.anomaly.detection.connector.repository.ErpConnectorRepository;
import com.anomaly.detection.tenant.entity.Tenant;
import com.anomaly.detection.tenant.entity.TenantErpConnection;
import com.anomaly.detection.tenant.repository.TenantErpConnectionRepository;
import com.anomaly.detection.tenant.repository.TenantRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class TenantBudgetScopeService {

    private final ErpConnectorRepository repository;
    private final TenantRepository tenantRepository;
    private final TenantErpConnectionRepository tenantErpConnectionRepository;
    private final ObjectMapper objectMapper;

    public TenantBudgetScopeService(ErpConnectorRepository repository,
                                    TenantRepository tenantRepository,
                                    TenantErpConnectionRepository tenantErpConnectionRepository,
                                    ObjectMapper objectMapper) {
        this.repository = repository;
        this.tenantRepository = tenantRepository;
        this.tenantErpConnectionRepository = tenantErpConnectionRepository;
        this.objectMapper = objectMapper;
    }

    BudgetTemplateDTO effectiveBudgetTemplate(TenantErpConnection link, ErpConnector erp) {
        String json = null;
        if (link != null && link.getBudgetTemplateJson() != null && !link.getBudgetTemplateJson().isBlank()) {
            json = link.getBudgetTemplateJson();
        } else if (erp != null) {
            json = erp.getBudgetTemplateJson();
        }
        if (json == null || json.isBlank()) return null;
        try {
            return objectMapper.readValue(json, BudgetTemplateDTO.class);
        } catch (Exception _) {
            return null;
        }
    }

    List<TenantErpConnection> budgetEnabledConnections(UUID tenantId) {
        List<TenantErpConnection> out = new ArrayList<>();
        for (TenantErpConnection link : tenantErpConnectionRepository.findByTenantId(tenantId)) {
            ErpConnector erp = repository.findById(link.getConnectorId()).orElse(null);
            if (erp == null || erp.getBudgetTemplateJson() == null) continue;
            try {
                BudgetTemplateDTO cfg = objectMapper.readValue(erp.getBudgetTemplateJson(), BudgetTemplateDTO.class);
                if (cfg != null) {
                    out.add(link);
                }
            } catch (Exception _) { /* malformed budget template JSON; skip this connector */ }
        }
        return out;
    }

    List<Map<String, Object>> budgetConnectorsList(List<TenantErpConnection> links) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (TenantErpConnection link : links) {
            ErpConnector erp = repository.findById(link.getConnectorId()).orElse(null);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("connectorId", link.getConnectorId());
            m.put("connectorName", erp != null ? erp.getName() : null);
            m.put("connectorColor", erp != null ? erp.getColor() : null);
            m.put("externalId", link.getExternalId());
            out.add(m);
        }
        return out;
    }

    List<Tenant> overviewTenants() {
        if (isAdmin()) {
            return tenantRepository.findByRoleNot(Role.ADMIN, Pageable.unpaged()).getContent();
        }
        UUID tenantId = TenantContext.getTenantId();
        if (tenantId == null) return List.of();
        return tenantRepository.findById(tenantId).map(List::of).orElse(List.of());
    }

    Map<String, Object> copyMap(Map<?, ?> source) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : source.entrySet()) out.put(String.valueOf(entry.getKey()), entry.getValue());
        return out;
    }

    Object firstNonBlank(Object... values) {
        for (Object value : values) {
            if (value != null && !String.valueOf(value).isBlank()) return value;
        }
        return null;
    }

    private boolean isAdmin() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(authority -> "ADMIN".equals(authority.getAuthority()));
    }
}
