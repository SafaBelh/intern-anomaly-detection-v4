# AnomalyIQ Frontend Handoff

> **New to AnomalyIQ? Start with the [repository root README](../README.md)** —
> it explains the product, who uses it, and how the frontend and backend fit
> together. This file goes deep on the frontend only.

## About AnomalyIQ (the product)

AnomalyIQ is a multi-tenant system that detects anomalies in a client's recurring
business documents — invoices, orders, receptions, contracts pulled from their
ERP — and tracks budget consumption. The backend learns the *normal statistical
shape* of every recurring document flow and flags deviations (wrong amounts,
duplicates, missing documents, unusual volume or timing); the serious cases
become alerts. The defining design choice is that **ERP-specific columns are
configuration, not code** — administrators configure connectors and mappings, and
the app renders the generic models the backend produces.

## This frontend, specifically

This is the React UI for AnomalyIQ — the professional interface administrators and
tenants use to configure ERP connectors, deploy pipelines, inspect documents,
review anomalies, follow alerts, analyze budget consumption, and configure
embeddable widgets. It renders backend models and never computes authoritative
business totals itself.

The UI language is intentionally French. Keep product labels, screen wording, and business explanations in French unless the product language strategy changes.

## Beginner Reading Path

Read in this order if you are new to the project:

1. This README.
2. `src/app/APP_README.md` if one is added later, otherwise inspect `src/app/router/AppRouter.jsx` and `src/app/layout/AppShell.jsx`.
3. `src/shared/api/apiClient.js` to understand auth and tenant headers.
4. `src/features/integrations/INTEGRATIONS_README.md` because connector configuration is the source of most app behavior.
5. `src/features/pipelines/PIPELINES_README.md` because pipelines execute the configured ERP flows.
6. `src/features/budget/BUDGET_README.md` because it contains the most business-heavy calculations and screens.
7. `src/features/widgets/WIDGETS_README.md` if working on embedded ERP widgets.

## What The Frontend Does

AnomalyIQ is configuration-driven. The frontend does not hardcode ERP column names such as `centre`, `article`, or `supplier`. Instead, administrators configure connectors and mappings; the backend normalizes ERP rows into generic documents, series, alerts, and budget views; the frontend renders those backend models.

```mermaid
flowchart TD
  Admin[Admin user] --> Integrations[Integrations wizard]
  Integrations --> Connector[Connector + pipeline templates]
  Connector --> Backend[Java backend]
  Backend --> Documents[Generic documents]
  Documents --> Series[Series + anomalies]
  Documents --> Budget[Budget analysis]
  Series --> UI[Dashboards, alerts, explorer]
  Budget --> UI
```

## Technology Stack

| Concern | Tool |
|---|---|
| Runtime | React 19 |
| Build | Vite |
| Routing | React Router |
| State | Redux Toolkit + React Redux |
| API | Axios via `src/shared/api/apiClient.js` |
| Charts | Recharts |
| Icons | Lucide React |
| Styling | CSS Modules + global tokens |
| Quality | ESLint, Knip, Vite build |

## Commands

Run from this frontend project directory, meaning the directory that contains this README.

```powershell
npm install
npm run dev
npm run build
npx eslint src
npx knip
```

Use `npm run build` before handoff because it builds both the main app and the static widget bundle served by the backend.

## Environment

Create `.env.local` from `.env.example` when needed.

| Variable | Purpose |
|---|---|
| `VITE_API_BASE_URL` | Backend API base URL, usually `http://localhost:8080/api`. |

Do not commit secrets or local environment files.

## Top-Level Structure

```txt
<frontend-root>/
  src/
    app/          App bootstrap, providers, router, shell layout
    constants/    Cross-feature constants and UI config
    contexts/     React contexts for auth, toast, command palette
    features/     Product domains and route-level screens
    shared/       Reusable API, UI, layout, and cross-feature actions
    store/        Redux store wiring
    styles/       Design tokens and global CSS
    utils/        Small generic helpers
  public/         Static public assets
  dist/           Generated build output
```

## App Composition Flow

```mermaid
flowchart TD
  Main[src/main.jsx] --> App[src/app/App.jsx]
  App --> Providers[src/app/providers/AppProviders.jsx]
  Providers --> Router[src/app/router/AppRouter.jsx]
  Router --> Shell[src/app/layout/AppShell.jsx]
  Shell --> Feature[Lazy feature route]
```

`AppShell` is the authenticated application frame. It owns the sidebar, topbar, command palette provider, protected route rendering, initial data loading, and logout flow. `/widgets` is intentionally outside `AppShell` so Widget Studio has a standalone surface.

## Feature Folders

Every feature follows this shape when it needs the folder:

```txt
features/<feature>/
  api/          Backend endpoint wrappers
  model/        Redux slices, selectors, actions, and domain state helpers
  pages/        Route-level screens
  components/   Feature-only components
  utils/        Pure feature-specific helpers
```

| Feature | Role |
|---|---|
| `alerts` | Alert center and alert state cache. |
| `anomalies` | Anomaly list, details, filters, and resolution UI. |
| `audit` | Audit log cache/actions. |
| `auth` | Login and session model. |
| `budget` | Budget analysis, forecasts, ERP budget tabs, simulations. |
| `dashboard` | Admin and tenant landing dashboards. |
| `documents` | Generic document API/cache used by Explorer and dashboards. |
| `explorer` | Document explorer, manual document creation, OCR helper flow. |
| `integrations` | ERP connector wizard, adapter SQL workbench, deploy flow. |
| `pipelines` | Pipeline list, config modal, run reports, workspace/series config. |
| `series` | Statistical series overview and detail analysis. |
| `settings` | Application settings screen. |
| `tenants` | Platform tenant management and ERP connection panels. |
| `widgets` | Standalone Widget Studio and embeddable Lit widgets. |

## API Boundary

All HTTP calls must go through `src/shared/api/apiClient.js` directly or through feature API wrappers.

`apiClient` handles:

- JWT `Authorization` header.
- Engine-admin tenant impersonation through `adminTenantId` -> `X-Tenant-ID`.
- One refresh retry on `401`.
- Normalized error messages.

Do not scatter raw `fetch` or raw `axios` calls in components.

## State Management

Redux stores durable app state and server-backed caches. Component state handles local UI state such as selected tabs, draft forms, modal visibility, and temporary filters.

Important store areas:

| Area | Purpose |
|---|---|
| `auth` | Current user/session data. |
| `tenants` | Platform tenants and tenant-scoped cache. |
| `documents` | Generic document cache by tenant. |
| `pipelines` | Pipeline list and local updates after edits/runs. |
| `alerts` | Alert cache and status changes. |
| `audit` | Audit log cache. |

## Styling System

- Global variables live in `src/styles/tokens.css`.
- Global utilities/base CSS live in `src/styles/global.css`.
- Feature and component styles use CSS Modules next to the component.
- Avoid inline styles for production UI. Small dynamic CSS variables are acceptable when needed.

## Core Product Concepts

### Connector

A connector describes an ERP source: connection, schema, auth, pipeline templates, tenant matching, budget mapping, widget public key, and deployment metadata.

### Adapter SQL

Adapter SQL is the configured query that transforms ERP-specific tables into the generic contract expected by AnomalyIQ. The query still runs against the ERP/source database; the app stores the mapping and roles.

### Generic Document

The UI displays invoices, orders, and other ERP records as generic documents. A document has a type, amount, date, status, source key, group key, budget key, and extra fields.

### Series

A series is a statistical baseline for a group of documents. It has volume, average amount, rhythm, seasonality, and lifecycle state.

### Budget Pointer

A budget pointer is a stable business key such as `centre=30|article=300`. Different ERP tables may use different physical column names, but the connector maps them to the same logical axes.

## Illustrative Budget Example (Not Hardcoded)

The following values are examples only. They explain the mapping shape; do not hardcode these ERP column names or values in frontend code.

```txt
ERP facture line: SERCBU=30, SERART=300, amount=12,000
ERP budget row:   PTRCLE1=30, PTRCLE2=300, alloue=152,000

Connector mapping:
  SERCBU  -> centre
  SERART  -> article
  PTRCLE1 -> centre
  PTRCLE2 -> article

Stable budget key:
  centre=30|article=300
```

The UI does not guess this mapping. It renders the backend result after the backend uses the connector configuration.

## Main User Flows

### Connector Deployment

```mermaid
flowchart TD
  Admin[Admin opens Integrations] --> Wizard[Connector wizard]
  Wizard --> SQL[Adapter SQL workbench]
  SQL --> Templates[Pipeline + budget templates]
  Templates --> Tenants[Tenant linking]
  Tenants --> Deploy[Deploy activation]
  Deploy --> Pipelines[Backend creates tenant pipelines]
```

### Pipeline Monitoring

```mermaid
flowchart TD
  Pipeline[Pipeline run] --> Documents[Documents cache]
  Documents --> Series[Series]
  Series --> Anomalies[Anomalies]
  Anomalies --> Alerts[Alerts]
  Documents --> Budget[Budget analysis]
  Alerts --> UI[Dashboard and alert center]
  Budget --> UI
```





