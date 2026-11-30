package com.anomaly.detection.config;

import java.util.UUID;

public class TenantContext {

    private TenantContext() {}

    private static final ThreadLocal<UUID> CURRENT_TENANT = new ThreadLocal<>();
    private static final ThreadLocal<UUID> CURRENT_CONNECTOR = new ThreadLocal<>();
    private static final ThreadLocal<String> CURRENT_EXTERNAL_ID = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> IS_ERP_SESSION = ThreadLocal.withInitial(() -> false);

    public static void setTenantId(UUID tenantId) {
        CURRENT_TENANT.set(tenantId);
    }

    public static UUID getTenantId() {
        return CURRENT_TENANT.get();
    }

    public static void setConnectorId(UUID connectorId) {
        CURRENT_CONNECTOR.set(connectorId);
    }

    public static UUID getConnectorId() {
        return CURRENT_CONNECTOR.get();
    }

    public static void setExternalId(String externalId) {
        CURRENT_EXTERNAL_ID.set(externalId);
    }

    public static String getExternalId() {
        return CURRENT_EXTERNAL_ID.get();
    }

    public static void setIsErpSession(boolean isErpSession) {
        IS_ERP_SESSION.set(isErpSession);
    }

    public static boolean isErpSession() {
        return Boolean.TRUE.equals(IS_ERP_SESSION.get());
    }

    public static void clear() {
        CURRENT_TENANT.remove();
        CURRENT_CONNECTOR.remove();
        CURRENT_EXTERNAL_ID.remove();
        IS_ERP_SESSION.remove();
    }

    public static TenantScope withTenant(UUID tenantId) {
        UUID previous = getTenantId();
        UUID prevConnector = getConnectorId();
        String prevExternalId = getExternalId();
        boolean prevErp = isErpSession();
        setTenantId(tenantId);

        if (!prevErp) {
            CURRENT_CONNECTOR.remove();
            CURRENT_EXTERNAL_ID.remove();
            IS_ERP_SESSION.remove();
        }
        return new TenantScope(previous, prevConnector, prevExternalId, prevErp);
    }

    public static class TenantScope implements AutoCloseable {
        private final UUID previousTenant;
        private final UUID prevConnector;
        private final String prevExternalId;
        private final boolean prevErp;

        TenantScope(UUID previousTenant, UUID prevConnector, String prevExternalId, boolean prevErp) {
            this.previousTenant = previousTenant;
            this.prevConnector = prevConnector;
            this.prevExternalId = prevExternalId;
            this.prevErp = prevErp;
        }

        @Override
        public void close() {
            if (previousTenant != null) setTenantId(previousTenant);
            else CURRENT_TENANT.remove();
            if (prevConnector != null) setConnectorId(prevConnector);
            else CURRENT_CONNECTOR.remove();
            if (prevExternalId != null) setExternalId(prevExternalId);
            else CURRENT_EXTERNAL_ID.remove();
            setIsErpSession(prevErp);
        }
    }
}
