package com.anomaly.detection.tenant.dto;

import lombok.Data;
import java.util.List;

// Payload for auto-creating platform tenants straight from a connector's tenant JSON
// (username + password per tenant), so an admin no longer has to create each tenant by hand
// in the Tenants view before linking it to a connector.
@Data
public class BulkCreateTenantsRequest {
    private List<Entry> tenants;

    @Data
    public static class Entry {
        private String externalId;   // ERP-side tenant id — echoed back so the UI can map the result to a link
        private String name;
        private String username;
        private String password;     // setup convenience only; hashed on create, never logged or persisted as-is
        private String color;
    }
}
