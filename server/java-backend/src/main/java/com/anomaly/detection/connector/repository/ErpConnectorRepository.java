package com.anomaly.detection.connector.repository;

import com.anomaly.detection.connector.entity.ErpConnector;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ErpConnectorRepository extends JpaRepository<ErpConnector, UUID> {
    Optional<ErpConnector> findByName(String name);
    boolean existsByName(String name);

    java.util.List<ErpConnector> findByFamilyKey(String familyKey);
}
