package com.anomaly.detection.series.repository;

import com.anomaly.detection.series.entity.Anomaly;
import com.anomaly.detection.series.enums.AnomalyType;
import com.anomaly.detection.series.enums.Severity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AnomalyRepository extends JpaRepository<Anomaly, UUID> {

    Optional<Anomaly> findByIdAndTenantId(UUID id, UUID tenantId);

    List<Anomaly> findAllByTenantId(UUID tenantId);

    List<Anomaly> findAllByTenantIdAndDocumentId(UUID tenantId, UUID documentId);

    List<Anomaly> findAllByTenantIdAndDocumentIdIn(UUID tenantId, java.util.Collection<UUID> documentIds);

    List<Anomaly> findAllByTenantIdAndAnomalyType(UUID tenantId, AnomalyType anomalyType);

    List<Anomaly> findAllByTenantIdAndSeverity(UUID tenantId, Severity severity);

    List<Anomaly> findAllByTenantIdAndAnomalyTypeAndSeverity(UUID tenantId, AnomalyType anomalyType, Severity severity);

    long countByTenantId(UUID tenantId);

    long countByTenantIdAndAnomalyType(UUID tenantId, AnomalyType anomalyType);

    long countByTenantIdAndSeverity(UUID tenantId, Severity severity);

    @org.springframework.data.jpa.repository.Query(
        "SELECT a.anomalyType, COUNT(a) FROM Anomaly a GROUP BY a.anomalyType")
    List<Object[]> countAllGroupedByType();

    @org.springframework.data.jpa.repository.Query(
        "SELECT a.anomalyType, COUNT(a) FROM Anomaly a WHERE a.tenantId = :tenantId GROUP BY a.anomalyType")
    List<Object[]> countGroupedByTypeForTenant(@org.springframework.data.repository.query.Param("tenantId") UUID tenantId);

    @org.springframework.data.jpa.repository.Query(
        "SELECT a.seriesId, COUNT(a) FROM Anomaly a WHERE a.tenantId = :tenantId AND a.seriesId IN :seriesIds GROUP BY a.seriesId")
    List<Object[]> countBySeriesIn(@org.springframework.data.repository.query.Param("tenantId") UUID tenantId,
                                   @org.springframework.data.repository.query.Param("seriesIds") List<UUID> seriesIds);

    @org.springframework.data.jpa.repository.Query(
        "SELECT a.anomalyType, COUNT(a) FROM Anomaly a WHERE a.tenantId = :tenantId AND a.seriesId IN :seriesIds GROUP BY a.anomalyType")
    List<Object[]> countByTypeForSeries(@org.springframework.data.repository.query.Param("tenantId") UUID tenantId,
                                        @org.springframework.data.repository.query.Param("seriesIds") List<UUID> seriesIds);

    List<Anomaly> findAllByTenantIdAndSeriesIdIn(UUID tenantId, List<UUID> seriesIds);

    void deleteAllByTenantIdAndDocumentId(UUID tenantId, UUID documentId);
    void deleteAllByTenantIdAndSeriesId(UUID tenantId, UUID seriesId);
    void deleteByIdAndTenantId(UUID id, UUID tenantId);
    Page<Anomaly> findAllByTenantId(UUID tenantId, Pageable pageable);
    Page<Anomaly> findAllByTenantIdAndAnomalyType(UUID tenantId, AnomalyType anomalyType, Pageable pageable);
    Page<Anomaly> findAllByTenantIdAndSeverity(UUID tenantId, Severity severity, Pageable pageable);
    Page<Anomaly> findAllByTenantIdAndAnomalyTypeAndSeverity(UUID tenantId, AnomalyType anomalyType, Severity severity, Pageable pageable);
}
