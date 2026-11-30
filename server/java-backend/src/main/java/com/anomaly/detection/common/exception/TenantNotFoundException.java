package com.anomaly.detection.common.exception;

public class TenantNotFoundException extends RuntimeException {
    public TenantNotFoundException(String id) {
        super("Tenant not found: " + id);
    }
}
