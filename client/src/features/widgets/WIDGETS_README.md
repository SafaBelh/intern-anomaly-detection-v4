# widgets — Widget Studio et widgets intégrables

## En bref

Les widgets sont de petites fenêtres AnomalyIQ affichées dans les écrans d'un ERP : alertes, anomalies, score d'une facture. L'admin les configure dans Widget Studio (`/widgets`). L'ERP les intègre avec un jeton JWT qu'il signe lui-même.

## Schéma

```mermaid
sequenceDiagram
  participant N as Navigateur (page ERP)
  participant E as Backend ERP
  participant W as Widget
  participant A as Backend AnomalyIQ
  N->>E: demande un jeton court
  E-->>N: JWT RS256
  N->>W: tokenProvider renvoie le JWT
  W->>A: /api/widgets + Bearer JWT
  A->>A: vérifie clé publique, émetteur, audience, expiration
  A-->>W: données du tenant
```

## Fichiers clés

| Fichier | Rôle |
|---|---|
| `WidgetsView.jsx` | La page `/widgets`, hors du cadre principal |
| `admin/WidgetsAdminView.jsx` | Widget Studio : connecteur, style, guide, enregistrement |
| `admin/WidgetPreview.jsx` | L'aperçu des widgets |
| `api/index.js` | `/admin/connectors/{id}/widget-config` |
| `catalog.js` | Les types de widgets et leurs valeurs par défaut |
| `embed/src/index.js` | Enregistre les éléments `anomaly-*` |
| `embed/src/elements/` | `AlertsWidget`, `AnomaliesWidget`, `ScoreWidget` |
| `embed/src/runtime/runtimeConfig.js` | La configuration au chargement |
| `embed/vite.config.js` | La construction du fichier des widgets |

## Comment ça marche

`npm run build:widgets` produit `widgets.esm.js` dans `server/java-backend/src/main/resources/static/widgets/embed/`. Le backend sert ce fichier.

Intégration dans une page ERP :

```html
<script type="module">
  import { setupAnomalyWidgets } from "https://<hote-anomalyiq>/api/widgets/embed/widgets.esm.js";
  setupAnomalyWidgets({
    endpoint: "https://<hote-anomalyiq>/api/widgets",
    tokenProvider: () => jetonSigneParLeBackendErp()
  });
</script>
<anomaly-alerts-workspace status-filter="PENDING"></anomaly-alerts-workspace>
```

| Champ du JWT | Sens |
|---|---|
| `iss` | L'émetteur, égal à celui du connecteur |
| `aud` | `anomalyiq-widgets` |
| `sub` | L'utilisateur ERP |
| `externalId` | Le client dans l'ERP, pour trouver le tenant |
| `scope` | Les actions permises (lecture, décision) |
| `exp` | Expiration courte |

La clé privée reste dans le backend de l'ERP. Le navigateur reçoit seulement le jeton signé.

## Exemple

Une démo complète est dans [widget-demo/](../../../../widget-demo/README.md).

Documentation complète : [DOCUMENTATION/14-widget](../../../../DOCUMENTATION/14-widget/).
