package com.anomaly.detection.series.repository;

import com.anomaly.detection.series.entity.Series;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SeriesRepository extends JpaRepository<Series, UUID> {

    Optional<Series> findByIdAndTenantId(UUID id, UUID tenantId);

    List<Series> findAllByConnectorIdAndActiveTrue(UUID connectorId);

    List<Series> findAllByTenantIdAndPipelineId(UUID tenantId, UUID pipelineId);

    List<Series> findAllByTenantIdAndPipelineIdAndActiveTrue(UUID tenantId, UUID pipelineId);

    @Query("""
            SELECT s FROM Series s
            WHERE s.tenantId   = :tenantId
            AND   s.pipelineId = :pipelineId
            AND   s.groupKey    = :groupKey
            AND   COALESCE(s.groupLabel, '')      = COALESCE(:groupLabel, '')
            AND   COALESCE(s.groupKeyExtras, '') = COALESCE(:groupKeyExtras, '')
            AND   s.active = true
            """)
    Optional<Series> findByCompositeGroupKey(
            @Param("tenantId")       UUID   tenantId,
            @Param("pipelineId")     UUID   pipelineId,
            @Param("groupKey")       String groupKey,
            @Param("groupLabel")     String groupLabel,
            @Param("groupKeyExtras") String groupKeyExtras
    );

    @Query("""
            SELECT s FROM Series s
            WHERE s.tenantId   = :tenantId
            AND   s.pipelineId = :pipelineId
            AND   s.groupKey   = :groupKey
            AND   COALESCE(s.groupKeyExtras, '') = COALESCE(:groupKeyExtras, '')
            AND   s.active = true
            ORDER BY s.updatedAt DESC NULLS LAST
            """)
    List<Series> findActiveByGroupIdentity(
            @Param("tenantId")       UUID   tenantId,
            @Param("pipelineId")     UUID   pipelineId,
            @Param("groupKey")       String groupKey,
            @Param("groupKeyExtras") String groupKeyExtras
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM Series s WHERE s.pipelineId = :pipelineId AND s.tenantId = :tenantId")
    void deleteAllByPipelineIdAndTenantId(
            @Param("pipelineId") UUID pipelineId,
            @Param("tenantId")   UUID tenantId
    );

    void deleteByIdAndTenantId(UUID id, UUID tenantId);

    Page<Series> findAllByTenantId(UUID tenantId, Pageable pageable);
    Page<Series> findAllByTenantIdAndPipelineId(UUID tenantId, UUID pipelineId, Pageable pageable);
    Page<Series> findAllByTenantIdAndPipelineIdAndActiveTrue(UUID tenantId, UUID pipelineId, Pageable pageable);

    List<Series> findAllByTenantIdAndConnectorIdAndExternalId(UUID tenantId, UUID connectorId, String externalId);
    Page<Series> findAllByTenantIdAndConnectorIdAndExternalId(UUID tenantId, UUID connectorId, String externalId, Pageable pageable);

    @Query("SELECT s FROM Series s WHERE s.tenantId = :tenantId AND s.pipelineId = :pipelineId AND s.n >= :minN")
    Page<Series> findSufficientByTenantIdAndPipelineId(@Param("tenantId") UUID tenantId,
            @Param("pipelineId") UUID pipelineId, @Param("minN") int minN, Pageable pageable);

    @Query("SELECT s FROM Series s WHERE s.tenantId = :tenantId AND s.connectorId = :connectorId "
         + "AND s.externalId = :externalId AND s.n >= :minN")
    Page<Series> findSufficientByTenantIdAndConnectorIdAndExternalId(@Param("tenantId") UUID tenantId,
            @Param("connectorId") UUID connectorId, @Param("externalId") String externalId,
            @Param("minN") int minN, Pageable pageable);
    long countByTenantId(UUID tenantId);
}
