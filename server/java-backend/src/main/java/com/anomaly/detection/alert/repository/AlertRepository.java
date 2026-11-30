package com.anomaly.detection.alert.repository;

import com.anomaly.detection.alert.entity.Alert;
import com.anomaly.detection.alert.enums.AlertStatus;
import com.anomaly.detection.series.enums.AnomalyType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AlertRepository extends JpaRepository<Alert, UUID> {

    Optional<Alert> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<Alert> findFirstByTenantIdAndAnomalyIdAndStatusOrderByCreatedAtDesc(
        UUID tenantId, UUID anomalyId, AlertStatus status
    );

    Optional<Alert> findFirstByTenantIdAndDocumentIdAndAnomalyTypeAndStatusOrderByCreatedAtDesc(
        UUID tenantId, UUID documentId, AnomalyType anomalyType, AlertStatus status
    );

    Optional<Alert> findByIdAndTenantIdAndConnectorIdAndExternalId(
        UUID id, UUID tenantId, UUID connectorId, String externalId
    );

    List<Alert> findAllByTenantIdAndStatus(UUID tenantId, AlertStatus status);

    List<Alert> findAllByTenantIdAndPipelineIdAndStatus(UUID tenantId, UUID pipelineId, AlertStatus status);

    List<Alert> findAllByTenantIdAndPipelineId(UUID tenantId, UUID pipelineId);

    List<Alert> findAllByTenantIdAndSeriesId(UUID tenantId, UUID seriesId);

    // Batch dedup for run-time alert creation: load existing active alerts for a set of documents
    // in one query, instead of an existence check per anomaly.
    List<Alert> findAllByTenantIdAndDocumentIdInAndStatusIn(UUID tenantId, List<UUID> documentIds, List<AlertStatus> statuses);

    @Query(
        "SELECT a.seriesId, COUNT(a) FROM Alert a WHERE a.tenantId = :tenantId AND a.seriesId IN :seriesIds GROUP BY a.seriesId")
    List<Object[]> countBySeriesIn(@Param("tenantId") UUID tenantId,
                                   @Param("seriesIds") List<UUID> seriesIds);

    List<Alert> findAllByTenantId(UUID tenantId);

    boolean existsByTenantIdAndSeriesIdAndAnomalyTypeAndDocumentIdAndStatusInAndDetectionDateAfter(
        UUID tenantId, UUID seriesId, AnomalyType type,
        UUID documentId, List<AlertStatus> statuses, LocalDate after
    );

    boolean existsByTenantIdAndSeriesIdAndAnomalyTypeAndStatusInAndDetectionDateAfter(
        UUID tenantId, UUID seriesId, AnomalyType type,
        List<AlertStatus> statuses, LocalDate after
    );

    @Query("SELECT COUNT(a) > 0 FROM Alert a WHERE a.tenantId = :tenantId AND a.seriesId = :seriesId " +
           "AND a.anomalyType = :type AND a.actualAmount = :amount AND a.detectionDate = :date " +
           "AND a.status IN :statuses AND a.detectionDate > :after")
    boolean existsByBusinessData(@Param("tenantId") UUID tenantId,
                                 @Param("seriesId") UUID seriesId,
                                 @Param("type") AnomalyType type,
                                 @Param("amount") Double amount,
                                 @Param("date") LocalDate date,
                                 @Param("statuses") List<AlertStatus> statuses,
                                 @Param("after") LocalDate after);

    void deleteAllByTenantIdAndPipelineId(UUID tenantId, UUID pipelineId);

    void deleteAllByTenantIdAndDocumentId(UUID tenantId, UUID documentId);

    void deleteByIdAndTenantId(UUID id, UUID tenantId);

    Page<Alert> findAllByTenantId(UUID tenantId, Pageable pageable);
    Page<Alert> findAllByTenantIdAndStatus(UUID tenantId, AlertStatus status, Pageable pageable);
    Page<Alert> findAllByTenantIdAndPipelineIdAndStatus(UUID tenantId, UUID pipelineId, AlertStatus status, Pageable pageable);

    List<Alert> findAllByTenantIdAndConnectorIdAndExternalId(UUID tenantId, UUID connectorId, String externalId);
    Page<Alert> findAllByTenantIdAndConnectorIdAndExternalId(UUID tenantId, UUID connectorId, String externalId, Pageable pageable);

    @Query("SELECT a.status, COUNT(a) FROM Alert a GROUP BY a.status")
    List<Object[]> countByStatusGrouped();

    @Query("SELECT a.status, COUNT(a) FROM Alert a WHERE a.tenantId = :tenantId GROUP BY a.status")
    List<Object[]> countByStatusGroupedByTenantId(@Param("tenantId") UUID tenantId);

    @Query("SELECT a.severity, COUNT(a) FROM Alert a WHERE a.tenantId = :tenantId GROUP BY a.severity")
    List<Object[]> countBySeverityGroupedByTenantId(@Param("tenantId") UUID tenantId);

    @Query("SELECT a.anomalyType, COUNT(a) FROM Alert a WHERE a.tenantId = :tenantId GROUP BY a.anomalyType")
    List<Object[]> countByTypeGroupedByTenantId(@Param("tenantId") UUID tenantId);

    long countByTenantId(UUID tenantId);
    long countByTenantIdAndSeverity(UUID tenantId, com.anomaly.detection.series.enums.Severity severity);

    @Query("SELECT a FROM Alert a WHERE a.tenantId = :tenantId " +
           "AND (:status IS NULL OR a.status = :status) " +
           "AND (:pipelineId IS NULL OR a.pipelineId = :pipelineId) " +
           "AND (:type IS NULL OR a.anomalyType = :type) " +
           "AND (:startDate IS NULL OR a.detectionDate >= :startDate) " +
           "AND (:endDate IS NULL OR a.detectionDate <= :endDate) " +
           "AND (:connectorId IS NULL OR a.connectorId = :connectorId) " +
           "AND (:externalId IS NULL OR a.externalId = :externalId)")
    Page<Alert> findFiltered(@Param("tenantId") UUID tenantId,
                             @Param("status") AlertStatus status,
                             @Param("pipelineId") UUID pipelineId,
                             @Param("type") AnomalyType type,
                             @Param("startDate") LocalDate startDate,
                             @Param("endDate") LocalDate endDate,
                             @Param("connectorId") UUID connectorId,
                             @Param("externalId") String externalId,
                             Pageable pageable);
}
