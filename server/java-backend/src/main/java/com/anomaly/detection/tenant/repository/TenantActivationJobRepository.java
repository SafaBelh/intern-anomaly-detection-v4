package com.anomaly.detection.tenant.repository;

import com.anomaly.detection.tenant.entity.TenantActivationJob;
import com.anomaly.detection.tenant.enums.ActivationJobStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TenantActivationJobRepository extends JpaRepository<TenantActivationJob, UUID> {
    List<TenantActivationJob> findByStatusOrderByCreatedAtAsc(ActivationJobStatus status);
    List<TenantActivationJob> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);
}
