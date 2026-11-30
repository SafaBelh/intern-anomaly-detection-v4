package com.anomaly.detection.document.repository;

import com.anomaly.detection.document.entity.Document;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.anomaly.detection.document.enums.DocumentStatus;
import com.anomaly.detection.document.enums.RecordType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DocumentRepository extends JpaRepository<Document, UUID> {

    Optional<Document> findByIdAndTenantId(UUID id, UUID tenantId);

    List<Document> findAllByTenantId(UUID tenantId);
    List<Document> findAllByTenantIdAndPipelineId(UUID tenantId, UUID pipelineId);
    List<Document> findAllByTenantIdAndPipelineIdAndRecordType(UUID tenantId, UUID pipelineId, RecordType recordType);
    List<Document> findAllByTenantIdAndPipelineIdAndRecordTypeAndIgnoredFalse(UUID tenantId, UUID pipelineId, RecordType recordType);

    List<Document> findAllByTenantIdAndIgnoredFalse(UUID tenantId);
    List<Document> findAllByTenantIdAndPipelineIdAndIgnoredFalse(UUID tenantId, UUID pipelineId);

    List<Document> findAllByTenantIdAndStatus(UUID tenantId, DocumentStatus status);
    List<Document> findAllByTenantIdAndPipelineIdAndStatus(UUID tenantId, UUID pipelineId, DocumentStatus status);

    long countByTenantId(UUID tenantId);
    long countByTenantIdAndStatus(UUID tenantId, DocumentStatus status);
    long countByTenantIdAndPipelineId(UUID tenantId, UUID pipelineId);
    long countByTenantIdAndPipelineIdAndStatus(UUID tenantId, UUID pipelineId, DocumentStatus status);

    Optional<Document> findTopByTenantIdAndPipelineIdAndGroupKeyAndAmountAndDate(
        UUID tenantId, UUID pipelineId, String groupKey, Double amount, LocalDate date
    );

    Optional<Document> findByTenantIdAndPipelineIdAndSourceKey(UUID tenantId, UUID pipelineId, String sourceKey);

    Optional<Document> findFirstByTenantIdAndPipelineIdAndSeriesIdAndDateAndIsFinalFalseAndIgnoredFalse(
        UUID tenantId, UUID pipelineId, UUID seriesId, LocalDate date
    );

    Optional<Document> findFirstByTenantIdAndPipelineIdAndGroupKeyAndDateAndIsFinalFalseAndIgnoredFalse(
        UUID tenantId, UUID pipelineId, String groupKey, LocalDate date
    );

    List<Document> findAllByTenantIdAndPipelineIdAndIsFinalTrueAndIgnoredFalse(
        UUID tenantId, UUID pipelineId
    );

    List<Document> findAllByTenantIdAndPipelineIdAndIsFinalFalseAndIgnoredFalse(
        UUID tenantId, UUID pipelineId
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Document i SET i.ignored = true WHERE i.id IN :ids AND i.tenantId = :tenantId")
    void markIgnored(@Param("ids") List<UUID> ids, @Param("tenantId") UUID tenantId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Document i SET i.ignored = true, i.status = :status, i.ignoreReason = :reason WHERE i.id IN :ids AND i.tenantId = :tenantId")
    void markIgnoredWithStatus(@Param("ids") List<UUID> ids, @Param("tenantId") UUID tenantId,
                               @Param("status") DocumentStatus status, @Param("reason") String reason);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Document i SET i.status = com.anomaly.detection.document.enums.DocumentStatus.ACTIVE, i.seriesId = :seriesId WHERE i.id IN :ids AND i.tenantId = :tenantId")
    void markActiveWithSeries(@Param("ids") List<UUID> ids, @Param("tenantId") UUID tenantId, @Param("seriesId") UUID seriesId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Document i SET i.ignored = true, i.status = :status, i.ignoreReason = :reason, i.seriesId = :seriesId WHERE i.id IN :ids AND i.tenantId = :tenantId")
    void markNoiseWithSeries(@Param("ids") List<UUID> ids, @Param("tenantId") UUID tenantId,
                             @Param("status") DocumentStatus status, @Param("reason") String reason,
                             @Param("seriesId") UUID seriesId);

    @Query("SELECT i FROM Document i WHERE i.tenantId = :tenantId AND i.groupKey = :groupKey AND i.ignored = false ORDER BY i.date ASC")
    List<Document> findByTenantIdAndGroupKey(@Param("tenantId") UUID tenantId, @Param("groupKey") String groupKey);

    List<Document> findAllByTenantIdAndSeriesId(UUID tenantId, UUID seriesId);

    @Query("SELECT COALESCE(SUM(i.amount),0) FROM Document i")
    double sumAllAmount();

    @Query("SELECT COALESCE(SUM(i.amount),0) FROM Document i WHERE i.tenantId = :tenantId")
    double sumAmountByTenantId(@Param("tenantId") UUID tenantId);

    @Query("SELECT COALESCE(SUM(i.amount),0) FROM Document i WHERE i.status = com.anomaly.detection.document.enums.DocumentStatus.ANOMALY")
    double sumAnomalyAmount();

    @Query("SELECT COALESCE(SUM(i.amount),0) FROM Document i WHERE i.tenantId = :tenantId AND i.status = com.anomaly.detection.document.enums.DocumentStatus.ANOMALY")
    double sumAnomalyAmountByTenantId(@Param("tenantId") UUID tenantId);

    @Query("SELECT EXTRACT(YEAR FROM i.date) as y, EXTRACT(MONTH FROM i.date) as m, COUNT(i), " +
           "SUM(CASE WHEN i.status = com.anomaly.detection.document.enums.DocumentStatus.ANOMALY THEN 1L ELSE 0L END), " +
           "COALESCE(SUM(i.amount),0), " +
           "COALESCE(SUM(CASE WHEN i.status = com.anomaly.detection.document.enums.DocumentStatus.ANOMALY THEN i.amount ELSE 0 END),0) " +
           "FROM Document i WHERE i.date IS NOT NULL " +
           "GROUP BY EXTRACT(YEAR FROM i.date), EXTRACT(MONTH FROM i.date) ORDER BY y, m")
    List<Object[]> monthlyTrendAllTenants();

    @Query("SELECT EXTRACT(YEAR FROM i.date) as y, EXTRACT(MONTH FROM i.date) as m, COUNT(i), " +
           "SUM(CASE WHEN i.status = com.anomaly.detection.document.enums.DocumentStatus.ANOMALY THEN 1L ELSE 0L END), " +
           "COALESCE(SUM(i.amount),0), " +
           "COALESCE(SUM(CASE WHEN i.status = com.anomaly.detection.document.enums.DocumentStatus.ANOMALY THEN i.amount ELSE 0 END),0) " +
           "FROM Document i WHERE i.tenantId = :tenantId AND i.date IS NOT NULL " +
           "GROUP BY EXTRACT(YEAR FROM i.date), EXTRACT(MONTH FROM i.date) ORDER BY y, m")
    List<Object[]> monthlyTrendByTenantId(@Param("tenantId") UUID tenantId);

    @Query("SELECT i.groupKey, COUNT(i), COALESCE(SUM(i.amount),0), " +
           "SUM(CASE WHEN i.status = com.anomaly.detection.document.enums.DocumentStatus.ANOMALY THEN 1L ELSE 0L END), " +
           "COALESCE(SUM(CASE WHEN i.status = com.anomaly.detection.document.enums.DocumentStatus.ANOMALY THEN i.amount ELSE 0 END),0) " +
           "FROM Document i WHERE i.tenantId = :tenantId " +
           "GROUP BY i.groupKey ORDER BY COUNT(i) DESC")
    List<Object[]> groupBreakdownByTenantId(@Param("tenantId") UUID tenantId);

    long countByTenantIdAndAmountLessThan(UUID tenantId, double max);
    long countByTenantIdAndAmountGreaterThanEqualAndAmountLessThan(UUID tenantId, double min, double max);
    long countByTenantIdAndAmountGreaterThanEqual(UUID tenantId, double min);

    @Query("SELECT i.groupKey, i.amount, i.status FROM Document i WHERE i.tenantId = :tenantId ORDER BY i.date")
    List<Object[]> scatterSampleByTenantId(@Param("tenantId") UUID tenantId, Pageable pageable);

    void deleteAllByTenantIdAndPipelineId(UUID tenantId, UUID pipelineId);
    void deleteByTenantIdAndPipelineIdAndRecordType(UUID tenantId, UUID pipelineId, RecordType recordType);
    void deleteByTenantIdAndPipelineIdAndRecordTypeAndCreatedByNot(UUID tenantId, UUID pipelineId, RecordType recordType, String createdBy);

    @Query("SELECT i.seriesId, COUNT(i), COALESCE(SUM(i.amount),0), " +
           "COALESCE(SUM(CASE WHEN i.status = com.anomaly.detection.document.enums.DocumentStatus.ANOMALY THEN i.amount ELSE 0 END),0) " +
           "FROM Document i WHERE i.tenantId = :tenantId AND i.pipelineId = :pipelineId " +
           "AND i.ignored = false AND i.seriesId IS NOT NULL AND i.date >= :start AND i.date < :end " +
           "GROUP BY i.seriesId")
    java.util.List<Object[]> aggregateRealisedBySeries(@Param("tenantId") UUID tenantId,
            @Param("pipelineId") UUID pipelineId, @Param("start") LocalDate start, @Param("end") LocalDate end);

    @Query("SELECT MAX(i.date) FROM Document i WHERE i.tenantId = :tenantId AND i.pipelineId = :pipelineId")
    LocalDate findMaxDocumentDate(@Param("tenantId") UUID tenantId, @Param("pipelineId") UUID pipelineId);

    @Query("SELECT MAX(i.date) FROM Document i WHERE i.tenantId = :tenantId "
         + "AND i.connectorId = :connectorId AND i.externalId = :externalId AND i.ignored = false")
    LocalDate findMaxDocumentDateForLink(@Param("tenantId") UUID tenantId,
            @Param("connectorId") UUID connectorId, @Param("externalId") String externalId);

    @Query("SELECT MIN(i.date) FROM Document i WHERE i.tenantId = :tenantId AND i.pipelineId = :pipelineId AND i.isFinal = false AND i.ignored = false")
    LocalDate findOldestProvisionalDate(@Param("tenantId") UUID tenantId, @Param("pipelineId") UUID pipelineId);

    void deleteByIdAndTenantId(UUID id, UUID tenantId);

    Page<Document> findAllByTenantId(UUID tenantId, Pageable pageable);
    Page<Document> findAllByTenantIdAndPipelineId(UUID tenantId, UUID pipelineId, Pageable pageable);
    Page<Document> findAllByTenantIdAndRecordType(UUID tenantId, RecordType recordType, Pageable pageable);
    Page<Document> findAllByTenantIdAndPipelineIdAndRecordType(UUID tenantId, UUID pipelineId, RecordType recordType, Pageable pageable);
    Page<Document> findAllByTenantIdAndPipelineIdAndRecordTypeAndGroupKey(UUID tenantId, UUID pipelineId, RecordType recordType, String groupKey, Pageable pageable);
    Page<Document> findAllByTenantIdAndPipelineIdAndRecordTypeAndBudgetAxisKey(
            UUID tenantId, UUID pipelineId, RecordType recordType, String budgetAxisKey, Pageable pageable);
    Page<Document> findAllByTenantIdAndStatus(UUID tenantId, DocumentStatus status, Pageable pageable);
    Page<Document> findAllByTenantIdAndPipelineIdAndStatus(UUID tenantId, UUID pipelineId, DocumentStatus status, Pageable pageable);

    @Query("SELECT i FROM Document i WHERE i.tenantId = :tenantId " +
           "AND (:pipelineId IS NULL OR i.pipelineId = :pipelineId) " +
           "AND (:status IS NULL OR i.status = :status) " +
           "AND (:recordType IS NULL OR i.recordType = :recordType) " +
           "AND (:budgetAxisKey IS NULL OR i.budgetAxisKey = :budgetAxisKey)")
    Page<Document> findPageByTenantFilters(@Param("tenantId") UUID tenantId,
                                           @Param("pipelineId") UUID pipelineId,
                                           @Param("status") DocumentStatus status,
                                           @Param("recordType") RecordType recordType,
                                           @Param("budgetAxisKey") String budgetAxisKey,
                                           Pageable pageable);

    @Query("SELECT i FROM Document i WHERE i.tenantId = :tenantId " +
           "AND i.connectorId = :connectorId AND i.externalId = :externalId " +
           "AND (:pipelineId IS NULL OR i.pipelineId = :pipelineId) " +
           "AND (:status IS NULL OR i.status = :status) " +
           "AND (:recordType IS NULL OR i.recordType = :recordType) " +
           "AND (:budgetAxisKey IS NULL OR i.budgetAxisKey = :budgetAxisKey)")
    Page<Document> findPageByTenantConnectorFilters(@Param("tenantId") UUID tenantId,
                                                    @Param("connectorId") UUID connectorId,
                                                    @Param("externalId") String externalId,
                                                    @Param("pipelineId") UUID pipelineId,
                                                    @Param("status") DocumentStatus status,
                                                    @Param("recordType") RecordType recordType,
                                                    @Param("budgetAxisKey") String budgetAxisKey,
                                                    Pageable pageable);

    List<Document> findAllByTenantIdAndSeriesIdAndIgnoredFalseAndDateBetween(
        UUID tenantId, UUID seriesId, LocalDate startDate, LocalDate endDate
    );

    List<Document> findAllByTenantIdAndConnectorIdAndExternalId(
        UUID tenantId, UUID connectorId, String externalId
    );

    List<Document> findAllByTenantIdAndConnectorIdAndExternalIdAndIgnoredFalseAndDateBetween(
        UUID tenantId, UUID connectorId, String externalId, LocalDate startDate, LocalDate endDate
    );

    Page<Document> findAllByTenantIdAndConnectorIdAndExternalId(
        UUID tenantId, UUID connectorId, String externalId, Pageable pageable
    );

    long countByTenantIdAndConnectorIdAndExternalId(
        UUID tenantId, UUID connectorId, String externalId
    );

    Optional<Document> findByIdAndTenantIdAndConnectorIdAndExternalId(
        UUID id, UUID tenantId, UUID connectorId, String externalId
    );

    long countByTenantIdAndConnectorIdAndExternalIdAndStatus(
        UUID tenantId, UUID connectorId, String externalId, DocumentStatus status
    );

    long countByTenantIdAndPipelineIdAndConnectorIdAndExternalIdAndStatus(
        UUID tenantId, UUID pipelineId, UUID connectorId, String externalId, DocumentStatus status
    );

    long countByTenantIdAndPipelineIdAndConnectorIdAndExternalId(
        UUID tenantId, UUID pipelineId, UUID connectorId, String externalId
    );

    long countByTenantIdAndPipelineIdAndRecordType(UUID tenantId, UUID pipelineId, RecordType recordType);

    Page<Document> findAllByTenantIdAndPipelineIdAndConnectorId(
        UUID tenantId, UUID pipelineId, UUID connectorId, Pageable pageable
    );

    Page<Document> findAllByTenantIdAndPipelineIdAndConnectorIdAndStatus(
        UUID tenantId, UUID pipelineId, UUID connectorId, DocumentStatus status, Pageable pageable
    );
}
