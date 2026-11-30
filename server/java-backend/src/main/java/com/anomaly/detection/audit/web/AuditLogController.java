package com.anomaly.detection.audit.web;

import com.anomaly.detection.config.TenantContext;
import com.anomaly.detection.audit.entity.AuditLog;
import com.anomaly.detection.audit.AuditLogRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/audit")
public class AuditLogController {

    private final AuditLogRepository repository;

    public AuditLogController(AuditLogRepository repository) {
        this.repository = repository;
    }

    @PostMapping
    public ResponseEntity<AuditLog> create(@RequestBody Map<String, String> body) {
        String action = body.get("action");
        if (action == null || action.isBlank()) {
            throw new IllegalArgumentException("action is required");
        }
        AuditLog entry = new AuditLog();
        entry.setTenantId(TenantContext.getTenantId());
        entry.setAction(truncate(action, 255));
        entry.setDetail(truncate(body.get("detail"), 1000));
        entry.setActor(truncate(body.get("actor"), 120));
        return ResponseEntity.status(HttpStatus.CREATED).body(repository.save(entry));
    }

    @GetMapping
    public ResponseEntity<Page<AuditLog>> list(@PageableDefault(size = 100) Pageable pageable) {
        boolean isAdmin = SecurityContextHolder.getContext().getAuthentication() != null
                && SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
                        .anyMatch(a -> "ADMIN".equals(a.getAuthority()));
        UUID tenantId = TenantContext.getTenantId();
        Page<AuditLog> page = (isAdmin || tenantId == null)
                ? repository.findAllByOrderByCreatedAtDesc(pageable)
                : repository.findAllByTenantIdOrderByCreatedAtDesc(tenantId, pageable);
        return ResponseEntity.ok(page);
    }

    private static String truncate(String value, int max) {
        if (value == null) return null;
        return value.length() <= max ? value : value.substring(0, max);
    }
}
