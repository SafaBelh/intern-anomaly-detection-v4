package com.anomaly.detection.tenant.repository;

import com.anomaly.detection.tenant.entity.Tenant;
import com.anomaly.detection.auth.enums.Role;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface TenantRepository extends JpaRepository<Tenant, UUID> {
    Optional<Tenant> findByName(String name);
    Optional<Tenant> findByUsername(String username);
    Optional<Tenant> findByEmail(String email);
    boolean existsByName(String name);
    boolean existsByUsername(String username);
    boolean existsByEmail(String email);

    Page<Tenant> findByRoleNot(Role role, Pageable pageable);
    long countByRoleNot(Role role);
}
