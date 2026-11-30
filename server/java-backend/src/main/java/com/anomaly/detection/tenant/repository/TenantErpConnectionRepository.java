package com.anomaly.detection.tenant.repository;

import com.anomaly.detection.tenant.entity.TenantErpConnection;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TenantErpConnectionRepository extends JpaRepository<TenantErpConnection, UUID> {
    boolean existsByConnectorId(UUID connectorId);
    long countByConnectorId(UUID connectorId);
    boolean existsByConnectorIdAndExternalId(UUID connectorId, String externalId);
    Optional<TenantErpConnection> findByConnectorIdAndExternalId(UUID connectorId, String externalId);

    @org.springframework.data.jpa.repository.Query("SELECT t.name FROM Tenant t JOIN TenantErpConnection tec ON t.id = tec.tenantId WHERE tec.connectorId = :connectorId")
    List<String> findTenantNamesByConnectorId(@org.springframework.data.repository.query.Param("connectorId") UUID connectorId);

    List<TenantErpConnection> findByTenantId(UUID tenantId);
    List<TenantErpConnection> findByConnectorId(UUID connectorId);
    Optional<TenantErpConnection> findByTenantIdAndConnectorId(UUID tenantId, UUID connectorId);
    Optional<TenantErpConnection> findByTenantIdAndConnectorIdAndExternalId(UUID tenantId, UUID connectorId, String externalId);
    void deleteByTenantIdAndConnectorId(UUID tenantId, UUID connectorId);
}
