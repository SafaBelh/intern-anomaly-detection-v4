package com.anomaly.detection.tenant.service;

import com.anomaly.detection.tenant.dto.BulkCreateTenantsRequest;
import com.anomaly.detection.tenant.dto.BulkCreateTenantsResponse;
import com.anomaly.detection.tenant.dto.CreateTenantRequest;
import com.anomaly.detection.tenant.dto.TenantDTO;
import com.anomaly.detection.tenant.dto.TenantResponseDTO;
import com.anomaly.detection.tenant.dto.UpdateTenantRequest;
import com.anomaly.detection.tenant.entity.Tenant;
import com.anomaly.detection.common.util.StringUtil;
import com.anomaly.detection.auth.enums.Role;
import com.anomaly.detection.common.exception.TenantNotFoundException;
import com.anomaly.detection.tenant.mapper.TenantMapper;
import com.anomaly.detection.tenant.repository.TenantRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.UUID;

@Service
public class TenantService {

    private static final Logger log = LoggerFactory.getLogger(TenantService.class);

    private final TenantRepository tenantRepository;
    private final TenantMapper tenantMapper;

    private final org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;

    public TenantService(TenantRepository tenantRepository,
                          TenantMapper tenantMapper,
                          org.springframework.security.crypto.password.PasswordEncoder passwordEncoder) {
        this.tenantRepository = tenantRepository;
        this.tenantMapper = tenantMapper;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public TenantResponseDTO create(CreateTenantRequest request) {
        if (request.password() == null || request.password().length() < 8) {
            throw new IllegalArgumentException("Le mot de passe doit contenir au moins 8 caractères.");
        }
        if (tenantRepository.existsByUsername(request.username())) {
            throw new IllegalArgumentException("Un locataire avec ce nom d'utilisateur existe déjà : " + request.username());
        }

        Tenant entity = new Tenant();
        entity.setName(request.name());
        entity.setUsername(request.username());
        entity.setEmail(null);
        entity.setPasswordHash(passwordEncoder.encode(request.password()));
        entity.setRole(Role.TENANT);
        entity.setActive(true);
        entity.setColor(request.color());

        Tenant saved = tenantRepository.save(entity);

        log.info("Tenant created: {} (username={})", saved.getName(), saved.getUsername());

        return tenantMapper.toResponseDTO(saved);
    }

    // Idempotent bulk create from a connector's tenant JSON: for each entry, reuse the platform
    // tenant if the username already exists, otherwise create it. Passwords are hashed and never
    // logged. Failures are collected per-entry so one bad row doesn't abort the whole import.
    @Transactional
    public BulkCreateTenantsResponse createBulk(BulkCreateTenantsRequest request) {
        BulkCreateTenantsResponse response = new BulkCreateTenantsResponse();
        List<BulkCreateTenantsRequest.Entry> entries = request.getTenants() == null
                ? List.of() : request.getTenants();
        for (BulkCreateTenantsRequest.Entry entry : entries) {
            response.getResults().add(resolveBulkEntry(entry));
        }
        response.setTotalRequested(entries.size());
        response.setTotalCreated(countByStatus(response, "created"));
        response.setTotalExisting(countByStatus(response, "existing"));
        response.setTotalFailed(countByStatus(response, "failed"));
        return response;
    }

    private int countByStatus(BulkCreateTenantsResponse response, String status) {
        return (int) response.getResults().stream()
                .filter(r -> status.equals(r.getStatus())).count();
    }

    private BulkCreateTenantsResponse.Result resolveBulkEntry(BulkCreateTenantsRequest.Entry entry) {
        BulkCreateTenantsResponse.Result result = new BulkCreateTenantsResponse.Result();
        result.setExternalId(entry.getExternalId());
        result.setUsername(entry.getUsername());
        try {
            if (entry.getUsername() == null || entry.getUsername().isBlank()) {
                throw new IllegalArgumentException("Nom d'utilisateur manquant");
            }
            Tenant existing = tenantRepository.findByUsername(entry.getUsername()).orElse(null);
            if (existing != null) {
                result.setTenantId(existing.getId());
                result.setName(existing.getName());
                result.setStatus("existing");
                return result;
            }
            if (entry.getPassword() == null || entry.getPassword().length() < 8) {
                throw new IllegalArgumentException("Mot de passe absent ou inférieur à 8 caractères");
            }
            Tenant entity = new Tenant();
            entity.setName(StringUtil.firstNonBlank(entry.getName(), entry.getUsername()));
            entity.setUsername(entry.getUsername());
            entity.setEmail(null);
            entity.setPasswordHash(passwordEncoder.encode(entry.getPassword()));
            entity.setRole(Role.TENANT);
            entity.setActive(true);
            entity.setColor(entry.getColor());
            Tenant saved = tenantRepository.save(entity);
            result.setTenantId(saved.getId());
            result.setName(saved.getName());
            result.setStatus("created");
            log.info("Tenant bulk-created: {} (username={})", saved.getName(), saved.getUsername());
        } catch (Exception e) {
            result.setStatus("failed");
            result.setReason(e.getMessage());
        }
        return result;
    }

    @Transactional
    public TenantResponseDTO update(UUID id, UpdateTenantRequest request) {
        Tenant tenant = tenantRepository.findById(id)
                .orElseThrow(() -> new TenantNotFoundException(id.toString()));

        if (request.name() != null) {
            tenant.setName(request.name());
        }
        if (request.active() != null) {
            tenant.setActive(request.active());
        }
        if (request.color() != null) {
            tenant.setColor(request.color());
        }
        if (request.automationEnabled() != null) {
            tenant.setAutomationEnabled(request.automationEnabled());
        }

        Tenant saved = tenantRepository.save(tenant);
        log.info("Tenant updated: {} (active={})", saved.getName(), saved.isActive());
        return tenantMapper.toResponseDTO(saved);
    }

    @Transactional
    public void delete(UUID id) {
        Tenant tenant = tenantRepository.findById(id)
                .orElseThrow(() -> new TenantNotFoundException(id.toString()));
        tenantRepository.delete(tenant);
        log.info("Tenant physically deleted: {} ({})", tenant.getName(), tenant.getId());
    }

    @Transactional(readOnly = true)
    public TenantDTO getById(UUID id) {
        return tenantRepository.findById(id)
                .map(tenantMapper::toDTO)
                .orElseThrow(() -> new TenantNotFoundException(id.toString()));
    }

    @Transactional(readOnly = true)
    public Page<TenantDTO> getAll(Pageable pageable) {
        return tenantRepository.findAll(pageable)
                .map(tenantMapper::toDTO);
    }

    @Transactional(readOnly = true)
    public TenantResponseDTO getByIdResponse(UUID id) {
        return tenantRepository.findById(id)
                .map(tenantMapper::toResponseDTO)
                .orElseThrow(() -> new TenantNotFoundException(id.toString()));
    }

    @Transactional(readOnly = true)
    public Page<TenantResponseDTO> getAllResponse(Pageable pageable) {
        return getAllResponse(pageable, false);
    }

    @Transactional(readOnly = true)
    public Page<TenantResponseDTO> getAllResponse(Pageable pageable, boolean includeSystem) {
        Page<Tenant> page = includeSystem
                ? tenantRepository.findAll(pageable)
                : tenantRepository.findByRoleNot(Role.ADMIN, pageable);
        return page.map(tenantMapper::toResponseDTO);
    }
}
