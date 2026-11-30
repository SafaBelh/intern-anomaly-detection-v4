package com.anomaly.detection.pipeline.repository;

import com.anomaly.detection.pipeline.entity.PipelineRunLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PipelineRunLogRepository extends JpaRepository<PipelineRunLog, UUID> {
    Optional<PipelineRunLog> findByIdAndTenantId(UUID id, UUID tenantId);
    List<PipelineRunLog> findAllByRunIdAndTenantIdOrderByCreatedAtAsc(UUID runId, UUID tenantId);
    List<PipelineRunLog> findAllByRunIdOrderByCreatedAtAsc(UUID runId);
    Page<PipelineRunLog> findAllByRunIdOrderByCreatedAtAsc(UUID runId, Pageable pageable);
    void deleteAllByRunIdAndTenantId(UUID runId, UUID tenantId);
    void deleteByIdAndTenantId(UUID id, UUID tenantId);
    Page<PipelineRunLog> findAllByTenantId(UUID tenantId, Pageable pageable);

    Page<PipelineRunLog> findAllByRunIdAndTenantIdOrderByCreatedAtAsc(UUID runId, UUID tenantId, Pageable pageable);

    @Query("SELECT l FROM PipelineRunLog l WHERE l.runId = :runId AND l.tenantId = :tenantId AND (:category IS NULL OR l.category IN :category) ORDER BY l.createdAt ASC")
    Page<PipelineRunLog> findAllByRunIdAndTenantIdAndCategoryIn(@Param("runId") UUID runId, @Param("tenantId") UUID tenantId, @Param("category") List<String> category, Pageable pageable);

    @Query("SELECT l.category, COUNT(l) FROM PipelineRunLog l WHERE l.runId = :runId AND l.tenantId = :tenantId GROUP BY l.category")
    List<Object[]> countByCategory(@Param("runId") UUID runId, @Param("tenantId") UUID tenantId);

    @Query("SELECT COUNT(l) FROM PipelineRunLog l WHERE l.runId = :runId AND l.tenantId = :tenantId AND l.status = 'SUCCESS' AND l.category = 'IMPORTED'")
    long countImportedByRunId(@Param("runId") UUID runId, @Param("tenantId") UUID tenantId);
}
