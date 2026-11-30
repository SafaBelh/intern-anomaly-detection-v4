# dashboard — les chiffres des tableaux de bord (admin et tenant)

## Ce que fait ce module

`dashboard` produit les chiffres affichés dans les tableaux de bord : les statistiques globales pour l'admin du moteur, et les statistiques et graphiques d'un tenant. Il ne possède aucune donnée : il **résume** des données d'autres modules (documents, alertes, séries, pipelines, budget) en DTO prêts à afficher.

```mermaid
flowchart TD
  UI["Tableau de bord"] --> C["Contrôleurs (/admin/stats · /stats)"]
  C --> S["AdminService · TenantDashboardService"]
  S --> R["repositories : document · alert · series · pipeline · connector · tenant"]
  S --> D["StatsDTO · TenantChartsDTO"]
```

## Endpoints

Tous sous `/api`. Les endpoints admin demandent le rôle `ADMIN` ; les endpoints tenant tournent dans le contexte du tenant de l'appelant (`X-Tenant-ID`).

### Statistiques globales — `AdminStatsController` (`ADMIN` seulement)

| Méthode | Chemin | Renvoie | Rôle |
|---|---|---|---|
| GET | `/api/admin/stats` | `StatsDTO` | Résumé global : nombre de tenants / pipelines / connecteurs, exécutions des 7 derniers jours (total / échecs / réussites), nombre de documents / anomalies / séries, montant total et montant en anomalie, tendance sur 12 mois, anomalies par type, alertes par statut. |
| GET | `/api/admin/stats/tenant/{tenantId}` | `StatsDTO` | Le même résumé pour un seul tenant (vue admin). |

### Statistiques du tenant — `TenantStatsController`

| Méthode | Chemin | Renvoie | Rôle |
|---|---|---|---|
| GET | `/api/stats` | `StatsDTO` | Les statistiques du tenant courant (via `TenantContext`). |
| GET | `/api/stats/charts` | `TenantChartsDTO` | Les séries de données des graphiques du tenant. |

## Fonctions importantes

| Fonction | Rôle |
|---|---|
| `AdminStatsController.getStats()` | Construit le `StatsDTO` global en comptant et additionnant à partir des repositories document, alert, series, pipeline, connector et tenant. |
| `AdminService.getStatsForTenant(tenantId)` | Le résumé d'un tenant, utilisé par `/admin/stats/tenant/{id}` et par `/stats`. |
| `TenantDashboardService.charts(tenantId)` | Construit les données des graphiques du tenant (`TenantChartsDTO`). |
| `StatsDTO.lastTwelve / toMonthBucket / toTypeCount` | Mise en forme de la tendance et de la répartition par type. |

## Notions

| Notion | Sens |
|---|---|
| Statistiques globales (admin) | Résumé sur tous les tenants ; seul l'admin du moteur le voit. |
| Statistiques du tenant | Documents, anomalies, alertes, montants et graphiques du tenant courant. |
| Modèle de lecture | Une réponse agrégée, mise en forme pour l'affichage ; la donnée de référence reste dans son module. |

## Fichiers

```txt
dashboard/
  dto/       StatsDTO, TenantChartsDTO
  service/   AdminService, TenantDashboardService
  web/       AdminStatsController, TenantStatsController
```

Les chiffres de référence (totaux budget, scores d'anomalie, profils des séries) sont calculés par leurs modules ; `dashboard` les lit et les regroupe. Les endpoints tenant restent dans le tenant de l'appelant, et seuls les endpoints admin donnent une vue sur tous les tenants.

Documentation complète : [DOCUMENTATION/13-dashboard](../../../../../../../../../DOCUMENTATION/13-dashboard/).
