# Widgets Feature

## Role

The widgets feature owns Widget Studio and the ERP-facing web component bundle. Administrators configure which widgets are enabled for a connector, while ERP host pages embed the generated widgets with an ERP-signed JWT.

## Beginner Mental Model

Widgets are small AnomalyIQ windows embedded inside an ERP portal. The ERP portal does not get AnomalyIQ secrets. Instead, its backend signs a short-lived token that proves the tenant/user context.

## Architecture Flow

```mermaid
flowchart TD
  Admin[Engine admin] --> Studio[Widget Studio /widgets]
  Studio --> Config[Connector widget config]
  Config --> Backend[Java backend]
  Backend --> Bundle[Static widgets.esm.js]
  ERP[ERP portal] --> Token[ERP backend signs JWT]
  ERP --> WebComponent[anomaly-* custom element]
  WebComponent --> WidgetApi[/api/widgets]
  WidgetApi --> Verify[Backend verifies connector public key]
  Verify --> Data[Alerts, anomalies, score]
```

## Folder Map

```txt
widgets/
  WidgetsView.jsx          Standalone route wrapper
  admin/                   Widget Studio UI and preview
  api/                     Admin connector/widget-config API wrapper
  catalog.js               Supported widget types and defaults
  embed/
    runtimeConfig.js       Public runtime API re-export
    vite.config.js         Bundle build config
    theme/                 Theme helper for preview/runtime
    src/
      index.js             Bundle entry and custom element registration
      core/                Shared Lit base class and styles
      elements/            Public custom elements
      runtime/             Runtime setup/config
      shared/              Fetch, adapters, formatters
```

## Important Files

| File | Responsibility |
|---|---|
| `WidgetsView.jsx` | Route wrapper for the standalone widget surface. |
| `admin/WidgetsAdminView.jsx` | Widget Studio page, connector selection, style controls, guide, save flow. |
| `admin/WidgetPreview.jsx` | In-app preview of configured widgets. |
| `api/index.js` | Calls `/admin/connectors` and `/admin/connectors/{id}/widget-config`. |
| `catalog.js` | Defines supported widget types and display metadata. |
| `embed/vite.config.js` | Builds the public ESM widget bundle. |
| `embed/src/index.js` | Registers the public custom elements. |
| `embed/src/core/AnomalyWidgetBase.js` | Shared base class for embedded widgets. |
| `embed/src/elements/AlertsWidget.js` | Alerts widget element. |
| `embed/src/elements/AnomaliesWidget.js` | Anomalies widget element. |
| `embed/src/elements/ScoreWidget.js` | Score/KPI widget element. |
| `embed/src/shared/apiFetch.js` | Runtime fetch wrapper using host-provided token. |
| `embed/src/runtime/runtimeConfig.js` | Runtime `setupAnomalyWidgets` configuration. |

## Runtime Contract

`npm run build:widgets` emits the public bundle to:

inside the backend project at:

```txt
src/main/resources/static/widgets/embed/widgets.esm.js
```

ERP hosts import that bundle and provide a token provider.

The following embed snippet is an example only. Replace the host, endpoint, and token provider with the real ERP integration values; do not hardcode the placeholder values.

```html
<script type="module">
  import { setupAnomalyWidgets } from "https://<anomalyiq-host>/api/widgets/embed/widgets.esm.js";

  setupAnomalyWidgets({
    endpoint: "https://<anomalyiq-host>/api/widgets",
    tokenProvider: () => getSignedAnomalyIqJwtFromYourErpBackend()
  });
</script>

<anomaly-alerts-workspace company-name="ERP client" status-filter="PENDING"></anomaly-alerts-workspace>
```

## JWT Claims

The browser receives only the signed JWT. It never receives the private key.

| Claim | Purpose |
|---|---|
| `iss` | ERP/connector issuer configured in AnomalyIQ. |
| `aud` | Audience, usually `anomalyiq-widgets`. |
| `sub` | ERP user or service subject. |
| `externalId` | Tenant/external id used to resolve connector tenant context. |
| `scope` or `scopes` | Allowed widget actions such as read or feedback. |
| `iat` | Issued-at timestamp. |
| `exp` | Short expiry timestamp. |
| `kid` | Optional key id when rotating public keys. |

## Security Model

```mermaid
sequenceDiagram
  participant Browser as ERP browser
  participant ERP as ERP backend
  participant Widget as Widget element
  participant Anomaly as AnomalyIQ backend
  Browser->>ERP: request short-lived widget JWT
  ERP-->>Browser: RS256 JWT
  Browser->>Widget: tokenProvider returns JWT
  Widget->>Anomaly: /api/widgets with Bearer token
  Anomaly->>Anomaly: verify connector public key + issuer + audience + expiry + scopes
  Anomaly-->>Widget: tenant-scoped widget data
```

## Pitfalls

- Do not mint real widget JWTs in the browser.
- Do not place ERP private keys in React code, connector JSON, or static assets.
- Do not serve a separate static ERP demo page unless the test approach is explicitly approved.
- Keep `/widgets` outside `AppShell`; Widget Studio is a standalone admin surface.
- Regenerate the static bundle after changing `embed/src` files.

## Verification

Run from the frontend project root, meaning the directory that contains the root frontend README:

```powershell
npm run build
npx eslint src
```

Manual check: open `/widgets`, select a connector, edit enabled widgets/style radius, save, review the integration guide, and verify the static bundle exists under the backend `static/widgets/embed` folder.
