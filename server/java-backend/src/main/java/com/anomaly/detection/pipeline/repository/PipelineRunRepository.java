package com.anomaly.detection.pipeline.repository;

import com.anomaly.detection.pipeline.entity.PipelineRun;
import org.springframework.data.jpa.repository.JpaRepository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PipelineRunRepository extends JpaRepository<PipelineRun, UUID> {
    Page<PipelineRun> findAllByTenantIdAndPipelineIdOrderByStartedAtDesc(UUID tenantId, UUID pipelineId, Pageable pageable);
    List<PipelineRun> findAllByTenantIdAndPipelineId(UUID tenantId, UUID pipelineId);
    List<PipelineRun> findTop10ByTenantIdAndPipelineIdOrderByStartedAtDesc(UUID tenantId, UUID pipelineId);
    Optional<PipelineRun> findTopByTenantIdAndPipelineIdOrderByStartedAtDesc(UUID tenantId, UUID pipelineId);
    void deleteAllByTenantIdAndPipelineId(UUID tenantId, UUID pipelineId);
    void deleteByIdAndTenantId(UUID id, UUID tenantId);
    Page<PipelineRun> findAllByTenantId(UUID tenantId, Pageable pageable);
    long countByStartedAtAfter(java.time.Instant after);
    long countByStatusAndStartedAtAfter(com.anomaly.detection.pipeline.enums.PipelineRunStatus status, java.time.Instant after);
    long countByTenantIdAndStartedAtAfter(UUID tenantId, java.time.Instant after);
    long countByTenantIdAndStatusAndStartedAtAfter(UUID tenantId, com.anomaly.detection.pipeline.enums.PipelineRunStatus status, java.time.Instant after);
}
