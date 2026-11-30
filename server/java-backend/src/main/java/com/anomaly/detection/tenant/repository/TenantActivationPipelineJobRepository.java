package com.anomaly.detection.tenant.repository;

import com.anomaly.detection.tenant.entity.TenantActivationPipelineJob;
import com.anomaly.detection.tenant.enums.ActivationJobStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TenantActivationPipelineJobRepository extends JpaRepository<TenantActivationPipelineJob, UUID> {
    List<TenantActivationPipelineJob> findByActivationJobId(UUID activationJobId);
    List<TenantActivationPipelineJob> findByActivationJobIdAndStatus(UUID activationJobId, ActivationJobStatus status);
    Optional<TenantActivationPipelineJob> findTopByPipelineIdOrderByStartedAtDesc(UUID pipelineId);
}
