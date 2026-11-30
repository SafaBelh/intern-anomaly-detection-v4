# 01 — Configuration et contexte du tenant (`config/`)

## En bref

Ce dossier prépare chaque requête : il vérifie le jeton, détermine **à quel tenant** appartient la requête, applique les règles d'accès et met en forme les réponses. Le point central est `TenantFilter` : il garantit que chaque utilisateur ne voit que les données de son organisation.

## Schéma

```mermaid
flowchart TD
  REQ["Requête HTTP"] --> PUB{"chemin public ?<br/>/auth/login ou /widgets/**"}
  PUB -->|oui| GO["continue sans contexte"]
  PUB -->|non| JWT["TenantFilter<br/>valide le JWT"]
  JWT --> TID["tenant_id du jeton<br/>→ TenantContext"]
  TID --> ADM{"rôle ADMIN ?"}
  ADM -->|oui| HDR["l'en-tête X-Tenant-ID<br/>peut choisir un autre tenant"]
  ADM -->|non| ERP["connector_id / external_id<br/>lus dans le jeton"]
  HDR --> CTRL["Contrôleur → service → requêtes filtrées par tenant"]
  ERP --> CTRL
  CTRL --> CLR["finally : TenantContext.clear()"]
```

## Fichiers clés

| Fichier | Rôle |
|---|---|
| [`TenantFilter.java`](../../server/java-backend/src/main/java/com/anomaly/detection/config/TenantFilter.java) | Valide le JWT, remplit `TenantContext`, le vide à la fin |
| [`TenantContext.java`](../../server/java-backend/src/main/java/com/anomaly/detection/config/TenantContext.java) | Garde le tenant courant (`ThreadLocal`) |
| [`SecurityConfig.java`](../../server/java-backend/src/main/java/com/anomaly/detection/config/SecurityConfig.java) | Règles d'accès par chemin, BCrypt |
| [`DataInitializer.java`](../../server/java-backend/src/main/java/com/anomaly/detection/config/DataInitializer.java) | Crée le compte `admin` au premier démarrage |
| [`AsyncConfig.java`](../../server/java-backend/src/main/java/com/anomaly/detection/config/AsyncConfig.java) | Pool de threads pour l'activation (3 en parallèle) |
| [`DotEnvLoader.java`](../../server/java-backend/src/main/java/com/anomaly/detection/config/DotEnvLoader.java) | Charge le fichier `.env` avant Spring |
| `PaginationConfig`, `CorsConfig`, `JacksonConfig`, `DataSourceConfig` | Pagination, CORS, JSON, base de données |

## Comment ça marche

**Le multi-tenant**
- Une seule base, et chaque ligne porte un `tenant_id`. Chaque requête filtre sur ce `tenant_id`.
- `TenantContext` garde le tenant de la requête en cours. Il est **toujours vidé** à la fin (`finally`), car les threads sont réutilisés.
- Pour le travail en arrière-plan (activation, planification), il n'y a pas de requête HTTP : le code remplit lui-même le contexte avec `TenantContext.withTenant(...)`, qui remet l'ancienne valeur à la fin.

**Les rôles**
- Deux rôles : `ADMIN` et `TENANT`, lus dans le claim `roles` du JWT.
- Seul un `ADMIN` peut changer de tenant avec l'en-tête `X-Tenant-ID` (écrans admin « voir ce tenant »).

**Les règles d'accès** (`SecurityConfig`)

| Chemin | Accès |
|---|---|
| `/auth/login`, `/widgets/**` | public (les widgets vérifient leur propre jeton, voir 14) |
| `/admin/**` | `ADMIN` |
| `/pipelines/**`, `/tenants/**`, `/documents/**`, `/alerts/**`, `/feedback/**`, `/series/**`, `/budget/**` | `TENANT` ou `ADMIN` |
| tout le reste | utilisateur connecté |

L'API est servie sous le préfixe `/api` (ex. `/api/alerts`).

**Autres réglages utiles**
- Les pages commencent à **1** (`?page=1` = première page), taille max 2000.
- CORS : localhost par défaut ; à régler avec `app.cors.allowed-origin-patterns` pour un serveur.
- Variables obligatoires : `JWT_SECRET`, `ENCRYPTION_KEY`, `ADMIN_PASSWORD`.
- `.env` est cherché dans `server/.env`, puis `.env`, puis `../.env` (le premier trouvé gagne).
- `@EnableScheduling` active toutes les tâches planifiées (pipelines, nettoyage, réconciliation de nuit, activation).
