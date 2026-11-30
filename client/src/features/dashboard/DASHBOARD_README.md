# Dashboard Feature

## Role

The dashboard feature is the landing area after login. It has platform-admin views for fleet-level monitoring and tenant views for operational monitoring.

## Beginner Mental Model

The dashboard is a cockpit. It does not own deep workflows; it summarizes key signals and links users to the feature that owns the detailed workflow.

## Main Flow

```mermaid
flowchart TD
  Route[Dashboard route] --> Role{User role}
  Role -->|engine_admin| Admin[AdminDashboardView]
  Role -->|tenant/SSO| Tenant[TenantDashboardView]
  Admin --> AdminApi[DashboardApi admin endpoints]
  Tenant --> TenantApi[DashboardApi tenant endpoints]
  AdminApi --> Cards[Admin sections]
  TenantApi --> Sections[Tenant sections]
```

## Folder Map

```txt
dashboard/
  api/                 Dashboard endpoint wrappers
  model/               Data shaping for admin and tenant dashboards
  pages/               Route-level dashboard pages
  components/admin/    Platform admin dashboard sections
  components/tenant/   Tenant dashboard sections
```

## Important Files

| File | Responsibility |
|---|---|
| `api/DashboardApi.js` | Calls admin stats/pipelines/alerts and tenant stats/chart endpoints. |
| `pages/DashboardView.jsx` | Route entry that chooses the correct dashboard experience. |
| `pages/AdminDashboardView.jsx` | Admin dashboard composition. |
| `pages/AdminDashboardOverview.jsx` | Admin overview content. |
| `pages/useAdminDashboardData.js` | Loads admin data and handles loading/error state. |
| `pages/TenantDashboardView.jsx` | Tenant dashboard composition. |
| `model/adminDashboardModel.js` | Shapes admin stats for presentation. |
| `model/tenantDashboardModel.js` | Shapes tenant stats for presentation. |
| `components/admin/*` | Admin tenants, pipelines, anomalies, and chrome sections. |
| `components/tenant/*` | Tenant KPIs, invoices, anomalies, alerts, pipelines, and charts. |

## Key Concepts

| Concept | Meaning |
|---|---|
| Admin dashboard | Cross-tenant visibility for platform operators. |
| Tenant dashboard | Scoped visibility for one tenant or selected tenant context. |
| KPI | Small number that summarizes a health signal. |
| Chrome | Page frame component that owns dashboard-specific layout. |

## Illustrative Example (Not Hardcoded)

The following values are examples only. They explain navigation behavior; do not hardcode role names beyond backend-supported roles.

```txt
Engine admin logs in.
Dashboard shows tenant count, active pipelines, fleet alerts, and anomalies.
Admin clicks a tenant.
Detailed work moves to Tenants, Pipelines, Alerts, or Anomalies features.
```

## Pitfalls

- Do not duplicate feature workflows here. Dashboard sections should summarize and navigate.
- Do not fetch raw documents for dashboard totals when a stats endpoint exists.
- Keep admin and tenant models separate to avoid role-specific shape bugs.

## Verification

Run from the frontend project root, meaning the directory that contains the root frontend README:

```powershell
npm run build
npx eslint src
```

Manual check: log in as engine admin and tenant user, then confirm each role lands on the expected dashboard and data is tenant-scoped correctly.
