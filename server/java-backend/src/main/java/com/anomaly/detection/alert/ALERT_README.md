# alert — les alertes levées sur les anomalies sérieuses

## Ce que fait ce module

Une **alerte** est une anomalie assez sérieuse pour demander l'attention d'une personne. Le moteur enregistre *toutes* les anomalies, mais seules celles avec un score **≥ 60** deviennent des alertes (`AlertService.createIfNeeded`, appelé pendant le score, voir [engine/run](../engine/run/RUN_README.md)).

Ce module enregistre les alertes, permet au tenant de les filtrer et de les lire, et gère leur statut (`PENDING` → traitée / ignorée, via [feedback](../feedback/FEEDBACK_README.md)).

```mermaid
flowchart LR
  sc[DocumentScorer] -->|"score ≥ 60"| cin["AlertService.createIfNeeded"]
  cin --> AL[(table Alert)]
  AL --> C["/alerts · /admin/alerts"] --> UI["centre d'alertes / widgets"]
```

## Endpoints

Tous sous `/api`. `/alerts` est limité au tenant (`X-Tenant-ID`) ; `/admin/alerts` demande le rôle `ADMIN`.

### `AlertController` — `/alerts` (tenant)

| Méthode | Chemin | Paramètres / Corps | Renvoie | Rôle |
|---|---|---|---|---|
| GET | `/api/alerts` | `status` (PENDING par défaut), `pipelineId`, `type`, `startDate`, `endDate`, page | `Page<AlertDTO>` | La liste filtrée des alertes du tenant. |
| GET | `/api/alerts/{id}` | — | `AlertDTO` | Une alerte. |
| PATCH | `/api/alerts/{id}/status` | `UpdateAlertStatusRequest` | `204` | Change le statut d'une alerte. |

### `AdminAlertController` — `/admin/alerts` (`ADMIN`)

| Méthode | Chemin | Renvoie | Rôle |
|---|---|---|---|
| GET | `/api/admin/alerts` | `Page<AlertDTO>` | Toutes les alertes, tous tenants confondus. |
| GET | `/api/admin/alerts/{id}` | `AlertDTO` | Une alerte (admin). |
| GET | `/api/admin/alerts/tenant/{tenantId}` | `Page<AlertDTO>` | Les alertes d'un tenant. |

## Fonctions importantes

| Fonction | Rôle |
|---|---|
| `AlertService.createIfNeeded(anomaly, document, amount, tenantId, pipelineId)` | Le seuil score ≥ 60 qui transforme une anomalie en alerte. |
| `AlertService.getFilteredAlerts(status, pipelineId, type, startDate, endDate, pageable)` | La liste du tenant avec tous les filtres. |
| `AlertService.getById(id)` / `updateStatus(id, tenantId, status)` | Lecture / changement de statut. |

## Fichiers

```txt
alert/
  dto/         AlertDTO, UpdateAlertStatusRequest
  entity/      Alert
  enums/       AlertStatus
  mapper/      AlertMapper
  repository/  AlertRepository
  service/     AlertService
  web/         AlertController, AdminAlertController
```

Documentation complète : [DOCUMENTATION/10-alert](../../../../../../../../../DOCUMENTATION/10-alert/).
