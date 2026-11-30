# Tenants Feature

## Role

The tenants feature manages platform tenants, tenant ERP connections, tenant credentials, source database settings, activation, and tenant-scoped pipeline visibility.

## Beginner Mental Model

A tenant is a customer/account workspace. One platform can host many tenants. A tenant connection links that workspace to a connector and the ERP-specific source details needed to run pipelines.

## Main Flow

```mermaid
flowchart TD
  Admin[Engine admin] --> Tenants[TenantsView.jsx]
  Tenants --> CRUD[Create/update/delete tenant]
  Tenants --> Connection[TenantErpConnection]
  Connection --> Source[TenantSourceDbForm]
  Connection --> Activate[POST activate]
  Activate --> Job[Activation job]
  Job --> Drawer[TenantPipelineDrawer]
```

## Folder Map

```txt
tenants/
  api/          Tenant and tenant-connection endpoint wrappers
  components/   Tenant forms, ERP connection panels, credentials, source DB form
  model/        Redux slice, selectors, actions, credential helpers
  pages/        Tenant list/view and pipeline drawer
  utils/        Shared tenant display helpers
```

## Important Files

| File | Responsibility |
|---|---|
| `api/tenantsApi.js` | Calls `/admin/tenants`, tenant connections, source connection, activation, bulk endpoints. |
| `pages/TenantsView.jsx` | Route-level tenant management screen. |
| `pages/TenantsList.jsx` | Tenant list/table component. |
| `pages/TenantPipelineDrawer.jsx` | Shows pipelines for a selected tenant. |
| `components/TenantForm.jsx` | Create/edit tenant form. |
| `components/TenantErpConnection.jsx` | Tenant connector/ERP connection panel. |
| `components/TenantCredentialsPanel.jsx` | Credential display/edit support. |
| `components/TenantSourceDbForm.jsx` | Source database settings for a tenant connection. |
| `model/tenantsSlice.js` | Tenant state cache. |
| `model/tenantActions.js` | Async tenant actions. |
| `model/tenantSelectors.js` | Selectors for active tenant and lists. |
| `utils/tenantsShared.js` | Shared labels/formatting helpers. |

## Key Concepts

| Concept | Meaning |
|---|---|
| Platform tenant | Customer/account record in AnomalyIQ. |
| Tenant connection | Link between a platform tenant and a connector/ERP source. |
| Source connection | Tenant-specific database/API credentials or URL. |
| Activation | Backend job that creates runtime pipelines for a tenant connection. |
| Bulk activation | Batch activation for many tenant connections. |

## Illustrative Example (Not Hardcoded)

The following values are examples only. They explain tenant setup; do not hardcode tenant names, external ids, or JDBC URLs.

```txt
Tenant: Clinique Nord
Connector: GroundTruth INAMI
ERP external id: CLINIQUE_NORD
Source DB: jdbc:postgresql://.../clinique_nord
Activation: creates invoice/order/budget pipelines for this tenant.
```

## Pitfalls

- Do not show credentials in logs, toasts, or screenshots.
- Do not confuse platform tenant id with ERP external id.
- Do not run activation from UI state only; backend job status is authoritative.
- Engine-admin tenant selection affects API calls through `adminTenantId` and `X-Tenant-ID`.

## Verification

Run from the frontend project root, meaning the directory that contains the root frontend README:

```powershell
npm run build
npx eslint src
```

Manual check: create/edit a test tenant, attach a connector, update source connection, activate in a safe environment, and verify the pipeline drawer shows the resulting pipelines.
