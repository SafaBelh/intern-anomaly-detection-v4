# tenant — tenants, connexions ERP, activation

## Ce que fait ce dossier

`tenant` gère les organisations de la plateforme : les **comptes tenant**, leurs **connexions ERP** (un lien entre un tenant et un connecteur, identifié par l'`externalId` de l'ERP, avec éventuellement une base source propre), et les **jobs d'activation** qui créent les vrais pipelines d'un tenant à partir des modèles du connecteur.

```mermaid
flowchart TD
  admin["Admin"] --> T["créer le tenant (/admin/tenants)"]
  admin --> L["relier tenant ↔ connecteur (/admin/tenant-connections)"]
  L --> ACT["activer (/{id}/activate ou /admin/tenant-activations/bulk)"]
  ACT --> J["TenantActivationService → jobs"] --> P["pipelines du tenant"]
```

## Endpoints

Tous sous `/api`.

### `TenantController` — `/admin/tenants` (`ADMIN`)

| Méthode | Chemin | Renvoie | Rôle |
|---|---|---|---|
| POST | `/api/admin/tenants` | `201 TenantResponseDTO` | Créer un tenant. |
| POST | `/api/admin/tenants/bulk` | résultat par tenant | Créer plusieurs tenants (JSON du connecteur). |
| GET | `/api/admin/tenants` | `Page<TenantResponseDTO>` | Lister (`active`, `includeSystem`). |
| GET | `/api/admin/tenants/{id}` | `TenantResponseDTO` | Un tenant. |
| PUT | `/api/admin/tenants/{id}` | `TenantResponseDTO` | Modifier. |
| DELETE | `/api/admin/tenants/{id}` | `204` | Supprimer. |

### `AdminTenantErpConnectionController` — `/admin/tenant-connections` (`ADMIN`)

| Méthode | Chemin | Renvoie | Rôle |
|---|---|---|---|
| POST | `/api/admin/tenant-connections` | `201 TenantErpConnectionDTO` | Relier un tenant à un connecteur (externalId, modèles, actif). |
| POST | `/api/admin/tenant-connections/bulk` | `BulkTenantErpConnectionResponse` | Créer plusieurs liens (207 si une partie échoue). |
| GET | `/api/admin/tenant-connections` | `List<TenantErpConnectionDTO>` | Lister (par `tenantId` / `connectorId`). |
| GET | `/api/admin/tenant-connections/{id}` | `TenantErpConnectionDTO` | Un lien. |
| PUT | `/api/admin/tenant-connections/{id}` | `TenantErpConnectionDTO` | Modifier le lien. |
| GET/PUT | `/api/admin/tenant-connections/{id}/source-connection` | `TenantSourceConnectionDTO` | Lire / régler la base source propre au tenant. |
| DELETE | `/api/admin/tenant-connections/{id}` | `204` | Supprimer le lien. |
| POST | `/api/admin/tenant-connections/{id}/activate` | `202 TenantActivationJobDTO` | Lancer un job d'activation pour le lien. |

### `TenantErpConnectionController` — `/tenant/erp-connections` (tenant)

| Méthode | Chemin | Renvoie | Rôle |
|---|---|---|---|
| GET | `/api/tenant/erp-connections` | `List<TenantErpConnectionDTO>` | Les connexions du tenant connecté. |

### `TenantActivationController` — `/admin/tenant-activations` (`ADMIN`)

| Méthode | Chemin | Renvoie | Rôle |
|---|---|---|---|
| GET | `/api/admin/tenant-activations/{id}` | `TenantActivationJobDTO` | Statut d'un job d'activation. |
| POST | `/api/admin/tenant-activations/{id}/retry` | `202` | Relancer les modèles en échec. |
| POST | `/api/admin/tenant-activations/bulk` | `202 Map` | Activer plusieurs external ids d'un connecteur. |
| GET | `/api/admin/tenant-activations/status` | `Map` | Statut d'activation par connecteur. |

## Fonctions importantes

| Fonction | Rôle |
|---|---|
| `TenantService.create / createBulk / update / delete / getAllResponse` | Cycle de vie des comptes. |
| `AdminTenantErpConnectionService.create / createBulk / update / getSourceConnection / updateSourceConnection` | Liens tenant ↔ connecteur + base source propre. |
| `TenantActivationService.createActivationJob / bulkActivate` | Lancer la création des pipelines à partir des modèles. |
| `TenantActivationStatusService.getJob / retryFailed / connectorActivationStatus` | Statut et relance des jobs. |
| `TenantActivationRunner / TenantActivationWorker` | Exécuter l'activation sur le pool de threads (3 en parallèle). |

## Fichiers

```txt
tenant/
  dto/ (tenant, connexion ERP, job d'activation, graphiques, base source)
  entity/(Tenant, TenantErpConnection, TenantActivationJob, TenantActivationPipelineJob), enums/, mapper/, repository/
  service/  TenantService, AdminTenantErpConnectionService,
            TenantActivationService + Runner + Worker + StatusService
  web/TenantController, AdminTenantErpConnectionController, TenantErpConnectionController, TenantActivationController
```

Documentation complète : [DOCUMENTATION/04-tenant](../../../../../../../../../DOCUMENTATION/04-tenant/).
