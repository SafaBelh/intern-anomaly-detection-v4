# client — l'organisation du code

## En bref

Le code est rangé par module métier (`features/`). Ce qui sert à plusieurs modules va dans `shared/`.

## Schéma

```mermaid
flowchart LR
  M["main.jsx"] --> A["app/App.jsx"] --> P["AppProviders.jsx"] --> R["AppRouter.jsx"] --> S["AppShell.jsx"] --> F["pages des modules<br/>chargées à la demande"]
```

`AppShell` est le cadre des pages connectées : menu, barre du haut, palette de commandes, chargement des données du tenant, déconnexion.

## Fichiers clés

```txt
src/app        démarrage, providers, routes, AppShell
src/features   les modules métier : auth, tenants, pipelines, alerts, budget…
src/shared     api/ (apiClient), ui/, layout/, model/, utils/
src/store      le store Redux
src/contexts   contextes React (session, notifications, palette)
src/constants  constantes de l'application
src/styles     couleurs, espacements, CSS global
src/utils      petites fonctions générales
```

Un module suit cette forme :

```txt
features/<module>/
  api/          appels au backend
  model/        slice Redux, sélecteurs, actions
  pages/        écrans
  components/   composants du module
  utils/        petites fonctions du module
```

## Comment ça marche

| Sujet | Règle |
|---|---|
| Appels API | Dans `features/<module>/api`, via `src/shared/api/apiClient.js` |
| État partagé | Redux : `alerts`, `audit`, `auth`, `documents`, `partners`, `pipelines`, `tenants` |
| État local | Onglets, formulaires, fenêtres, filtres : dans le composant |
| `shared/ui` | Composants génériques, sans logique métier |
| `shared/model` | Actions qui touchent plusieurs modules |
| Noms de fichiers | Composants en PascalCase, noms clairs |

Un composant reste dans son module tant qu'un seul module l'utilise.

## Exemple

```txt
Nouvel écran « Fournisseurs » :
features/suppliers/api/suppliersApi.js
features/suppliers/pages/SuppliersView.jsx
+ une route dans app/router/routes.jsx
```
