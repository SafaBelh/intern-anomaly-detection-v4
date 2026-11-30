# client — l'interface web d'AnomalyIQ

## En bref

Ici se trouve l'interface React d'AnomalyIQ. Elle sert à l'admin (connecteurs, tenants, déploiement) et au tenant (documents, séries, anomalies, alertes, budget, widgets).

L'interface **affiche** ce que calcule le backend. Elle ne calcule pas les totaux métier et ne contient aucun nom de colonne propre à un ERP.

La langue de l'interface est le **français**.

## Schéma

```mermaid
flowchart LR
  UI["Interface React"] -->|"apiClient.js<br/>JWT + X-Tenant-ID"| API["Backend Java<br/>/api"]
  API --> M["Documents · séries · anomalies<br/>alertes · budget"]
  M --> UI
```

## Lancer

Depuis le dossier `client/` :

```powershell
npm install
npm run dev      # mode développement
npm run build    # application + widgets
npm run lint     # vérification du code
```

Variable d'environnement (copier `.env.example` en `.env.local`) :

| Variable | Rôle |
|---|---|
| `VITE_API_BASE_URL` | Adresse de l'API, en général `http://localhost:8080/api` |

## Outils

| Besoin | Outil |
|---|---|
| Interface | React 19 + Vite |
| Navigation | React Router |
| État | Redux Toolkit |
| Appels API | Axios, via `src/shared/api/apiClient.js` |
| Graphiques | Recharts |
| Styles | CSS Modules + `src/styles/tokens.css` |

## Fichiers clés

```txt
src/
  main.jsx              point d'entrée
  app/                  App, providers, routes, AppShell (menu + barre du haut)
  features/<module>/    un dossier par écran : api/ model/ pages/ components/ utils/
  shared/               API, composants communs
  store/                Redux
  styles/               couleurs, espacements, CSS global
```

| Module | Écran |
|---|---|
| `integrations` | Assistant de connecteur ERP, SQL d'adaptateur, déploiement |
| `tenants` | Gestion des tenants et de leur lien ERP |
| `pipelines` | Liste, configuration et exécutions des pipelines |
| `documents` / `explorer` | Liste et recherche des documents |
| `series` | Séries et leur profil |
| `anomalies` / `alerts` | Anomalies, alertes, décisions |
| `budget` | Suivi budgétaire, prévisions, simulations |
| `dashboard` | Tableaux de bord admin et tenant |
| `widgets` | Widget Studio et widgets intégrables |
| `audit` / `settings` / `auth` | Journal, paramètres, connexion |

## Comment ça marche

- **Un seul point d'appel API** : `apiClient.js` ajoute le jeton JWT, ajoute `X-Tenant-ID` quand l'admin consulte un tenant, et refait une tentative après un `401`.
- **Redux** garde les données partagées (session, tenants, documents, pipelines, alertes). Les onglets, filtres et formulaires restent dans l'état local du composant.
- **`AppShell`** encadre les pages connectées. `/widgets` est en dehors, pour que Widget Studio ait sa propre page.

## Exemple

Un admin crée un connecteur AskGo dans `integrations`, lie les tenants, puis déploie. Le backend crée les pipelines. Le tenant ouvre ensuite `alerts` et voit les factures hors normale.

Documentation complète : [DOCUMENTATION/](../DOCUMENTATION/README.md).
