# dashboard — les tableaux de bord

## En bref

C'est la page d'accueil après la connexion. L'admin voit toute la plateforme. Le tenant voit son activité. Le tableau de bord résume, puis renvoie vers l'écran qui gère le détail.

## Schéma

```mermaid
flowchart LR
  R["DashboardView.jsx"] --> Q{"Rôle"}
  Q -->|engine_admin| A["AdminDashboardView"]
  Q -->|tenant / sso| T["TenantDashboardView"]
  A --> API["DashboardApi.js"]
  T --> API
```

## Fichiers clés

| Fichier | Rôle |
|---|---|
| `api/DashboardApi.js` | Statistiques et graphiques admin et tenant |
| `pages/DashboardView.jsx` | Choisit le bon tableau de bord |
| `pages/AdminDashboardView.jsx` | Le tableau de bord admin |
| `pages/useAdminDashboardData.js` | Chargement des données admin |
| `pages/TenantDashboardView.jsx` | Le tableau de bord tenant |
| `model/adminDashboardModel.js` | Mise en forme des chiffres admin |
| `model/tenantDashboardModel.js` | Mise en forme des chiffres tenant |
| `components/admin/` · `components/tenant/` | Les sections de chaque tableau de bord |

## Comment ça marche

- Les totaux viennent des endpoints de statistiques, pas des documents bruts.
- Les modèles admin et tenant sont séparés.

## Exemple

```txt
L'admin se connecte
→ nombre de tenants, pipelines actifs, alertes, anomalies
→ un clic sur un tenant ouvre l'écran Tenants
```

Documentation complète : [DOCUMENTATION/13-dashboard](../../../../DOCUMENTATION/13-dashboard/).
