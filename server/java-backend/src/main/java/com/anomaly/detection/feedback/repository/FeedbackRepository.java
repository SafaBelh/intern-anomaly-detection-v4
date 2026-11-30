package com.anomaly.detection.feedback.repository;

import com.anomaly.detection.feedback.entity.Feedback;
import org.springframework.data.jpa.repository.JpaRepository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.List;
import java.util.UUID;

public interface FeedbackRepository extends JpaRepository<Feedback, UUID> {
    Page<Feedback> findAllByTenantIdOrderByCreatedAtDesc(UUID tenantId, Pageable pageable);
    Page<Feedback> findAllByTenantIdAndPipelineIdOrderByCreatedAtDesc(UUID tenantId, UUID pipelineId, Pageable pageable);
    List<Feedback> findAllByTenantIdAndAlertId(UUID tenantId, UUID alertId);
    void deleteAllByTenantIdAndAlertId(UUID tenantId, UUID alertId);
    void deleteByIdAndTenantId(UUID id, UUID tenantId);
    Page<Feedback> findAllByTenantId(UUID tenantId, Pageable pageable);
}
