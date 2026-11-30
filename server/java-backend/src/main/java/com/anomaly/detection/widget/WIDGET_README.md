# widget — l'API des widgets intégrés (jeton JWT uniquement)

## Ce que fait ce module

`widget` est l'**API publique appelée par les widgets intégrés dans un ERP**. Elle montre au tenant ses alertes, ses anomalies, le score d'une facture, son budget et ses statistiques, directement dans les écrans de l'ERP.

Il n'y a **ni clé partagée ni connexion** : chaque requête porte un **JWT court signé par l'ERP**, que [security/WidgetTokenService](../security/SECURITY_README.md) vérifie avec la clé publique enregistrée sur le connecteur.

```mermaid
flowchart LR
  B["Navigateur ERP"] -->|"demande un jeton"| ERP["Backend ERP"]
  ERP -->|"JWT RS256"| B
  B -->|"Bearer JWT"| W["/widgets/**"]
  W --> V["WidgetTokenService.verify + requireScope"]
  V --> E["requireWidgetEnabled + enterScope (connectorId + externalId → tenant)"]
  E --> DATA["données du tenant"]
```

Chaque requête passe quatre contrôles :
1. le jeton est **vérifié** ;
2. le **droit** demandé est présent (`alerts:read`, `anomalies:read`, `alerts:feedback`, `score:read`, `budget:read`, `stats:read`) ;
3. le **type de widget est activé** sur le connecteur ;
4. le tenant est choisi à partir du `connectorId` + `externalId` du jeton.

## Séparation des tenants — deux tenants sur le même ERP

Un même connecteur ERP peut servir plusieurs tenants (même émetteur, même clé publique). Ils sont séparés par **une seule chose : le claim `externalId` (ou `tenantId`) du JWT**, que l'ERP met quand il signe le jeton de chaque tenant.

- `WidgetTokenService.verify` **exige** ce claim (sans lui, réponse `400`).
- `enterScope` le relie à un tenant de la plateforme par un lien `(connectorId, externalId)` **actif**. Pas de lien, ou lien désactivé → `404` : un jeton n'atteint que les tenants qu'un admin a reliés et laissés actifs (désactiver le lien coupe l'accès tout de suite).
- Chaque lecture est ensuite limitée à `TenantContext.getTenantId()`. Les endpoints **par id** (`alerts/{id}`, `anomalies/{id}`, `feedback/{alertId}`) utilisent `findByIdAndTenantId` : l'id d'un autre tenant renvoie `404`.
- Le contexte est posé à neuf pour chaque requête (vidé avant, vidé à nouveau dans un `finally`) : rien ne passe d'une requête à l'autre sur un thread réutilisé.

En clair : le jeton du tenant A ne lit jamais les données du tenant B, même sur un ERP partagé. La frontière est le claim `externalId` signé, que seule la clé privée de l'ERP peut produire.

## Endpoints

Tous sous `/api`, préfixe `/widgets`. Authentification : `Authorization: Bearer <JWT de l'ERP>` (pas de session).

| Méthode | Chemin | Droit · widget | Renvoie | Rôle |
|---|---|---|---|---|
| GET | `/api/widgets/alerts` | alerts:read · anomaly-alerts | `Page<AlertDTO>` | Les alertes du tenant (`status`, `type`, page). |
| GET | `/api/widgets/alerts/{id}` | alerts:read · anomaly-alerts | `AlertDTO` | Une alerte. |
| POST | `/api/widgets/feedback/{alertId}` | alerts:feedback · anomaly-alerts | `FeedbackDTO` | Décision sur une alerte depuis le widget. |
| GET | `/api/widgets/anomalies` | anomalies:read · anomaly-anomalies | `Page<AnomalyDTO>` | Les anomalies (`type`, `severity`, page). |
| GET | `/api/widgets/anomalies/aggregate` | anomalies:read · anomaly-anomalies | `Map` | Les compteurs regroupés. |
| GET | `/api/widgets/anomalies/{id}` | anomalies:read · anomaly-anomalies | `AnomalyDTO` | Une anomalie. |
| GET | `/api/widgets/anomalies/{id}/distribution` | anomalies:read · anomaly-anomalies | `Map` | La distribution autour d'une anomalie. |
| POST | `/api/widgets/score-check` | score:read · anomaly-score | `DetectResponse` | Score en direct d'une facture (corps `DocumentDTO`). Factures uniquement. |
| GET | `/api/widgets/budget/analysis` | budget:read | `Map` | Analyse budget (`targetDate`, `mode`). |
| GET | `/api/widgets/budget/series-analysis` | budget:read | `List<SeriesAnalysisDTO>` | Analyse budget des séries (`pipelineType`, `year`). |
| GET | `/api/widgets/stats` | stats:read | `StatsDTO` | Les statistiques du tenant pour le widget. |

## Fonctions importantes

| Fonction | Rôle |
|---|---|
| `WidgetApiController.authorize(authz, scope, widgetType)` | Le contrôle de chaque requête : vérifier le jeton → exiger le droit → widget activé → entrer dans le tenant. |
| `WidgetApiController.enterScope(connectorId, externalId)` | Trouve le tenant à partir du jeton ERP et marque la session comme venant de l'ERP ; le contexte est toujours vidé dans un `finally`. |
| `WidgetApiController.resolvePipelineOfKind(...)` | Choisit le pipeline du bon type du tenant pour le score en direct. |
| `WidgetTokenService.verify / requireScope` | Vérification de la signature et des droits (voir [security](../security/SECURITY_README.md)). |

## Fichiers

```txt
widget/
  web/WidgetApiController    les endpoints /widgets (authentifiés par JWT)
```

La vérification du jeton, la clé publique et le format du jeton sont dans `security/WidgetTokenService` et dans la configuration widget du connecteur.

Documentation complète : [DOCUMENTATION/14-widget](../../../../../../../../../DOCUMENTATION/14-widget/).
