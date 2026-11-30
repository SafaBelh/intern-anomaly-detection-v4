# 13 — Tableaux de bord (`dashboard/`)

## En bref

Ce dossier ne crée aucune donnée : il **lit** les tables des autres dossiers et en tire les chiffres et graphiques des tableaux de bord. Il y a deux publics : l'admin (tous les tenants) et le tenant (ses propres données).

## Schéma

```mermaid
flowchart LR
  subgraph admin["ADMIN — tous les tenants"]
    AS["AdminService"]
    AC["/api/admin/stats"]
  end
  subgraph tenant["TENANT — ses données"]
    TS["TenantDashboardService"]
    TC["/api/stats"]
  end
  DB[("documents · séries · anomalies<br/>alertes · pipelines · budget")] --> AS
  DB --> TS
```

## Fichiers clés

| Fichier | Rôle |
|---|---|
| [`service/AdminService.java`](../../server/java-backend/src/main/java/com/anomaly/detection/dashboard/service/AdminService.java) | Lectures paginées pour l'admin (documents, alertes, retours, pipelines…) |
| [`service/TenantDashboardService.java`](../../server/java-backend/src/main/java/com/anomaly/detection/dashboard/service/TenantDashboardService.java) | Graphiques d'un tenant |
| `web/AdminStatsController.java`, `web/TenantStatsController.java` | Routes |
| `dto/StatsDTO.java`, `tenant/dto/TenantChartsDTO.java` | Formats des réponses |

## Comment ça marche

**Côté admin** — chaque lecture existe en deux versions : tous les tenants, ou un tenant précis (ex. `getAllDocuments` / `getDocumentsByTenant`). Les écrans admin des alertes et des retours passent aussi par `AdminService`.

**Côté tenant** — `charts(tenantId)` renvoie 5 graphiques :

| Graphique | Contenu | Limite |
|---|---|---|
| Répartition par groupe | taux d'anomalie par groupe | 20 groupes (le vrai total est aussi renvoyé) |
| Distribution des montants | 4 tranches : 0–500, 500–2k, 2k–10k, 10k+ | — |
| Nuage de points | montant × anomalie | 300 points |
| Radar des pipelines | 4 axes par pipeline (voir plus bas) | — |
| Alertes | par gravité et par type, total, critiques | — |

**Le radar des pipelines** — 4 valeurs ramenées entre 0 et 100 :
- **Volume** : nombre de documents, comparé au pipeline le plus chargé.
- **Taux d'anomalie**.
- **Tolérance** : `tolerancePct` de la config.
- **Fraîcheur** : 100 si le pipeline a tourné aujourd'hui, puis baisse jusqu'à 0 après 7 jours.

```mermaid
flowchart LR
  R["lastRunAt"] --> F["fraîcheur = (1 − jours / 7) × 100<br/>bornée entre 0 et 100"]
```

Les limites (20 groupes, 300 points) gardent le tableau de bord rapide, même avec des centaines de milliers de documents.
