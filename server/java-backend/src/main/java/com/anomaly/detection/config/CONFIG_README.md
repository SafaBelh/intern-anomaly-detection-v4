# config — configuration Spring et multi-tenant

## Ce que fait ce dossier

`config` câble l'application : les règles de sécurité HTTP, le contexte du tenant pour chaque requête, la datasource, CORS, Jackson, les limites de pagination, le pool de threads, et la création du compte admin au premier démarrage. Il n'a pas d'endpoint, mais il **décide qui peut appeler quel endpoint** et **pour quel tenant tourne une requête**.

## Règles d'accès (`SecurityConfig`)

Toutes les routes sont sous `/api` :

| Route | Accès |
|---|---|
| `/auth/login` | public (`permitAll`) |
| `/widgets/**` | `permitAll` côté Spring : le contrôleur vérifie lui-même le JWT de l'ERP |
| `/admin/**` | `ADMIN` seulement |
| `/pipelines/**`, `/tenants/**` | `TENANT` ou `ADMIN` |
| `/documents/**`, `/alerts/**`, `/feedback/**`, `/series/**`, `/budget/**` | `TENANT` ou `ADMIN` |
| tout le reste | utilisateur connecté |

## Multi-tenant

```mermaid
flowchart LR
  req["requête + JWT"] --> f["TenantFilter"]
  f -->|"identité du jeton / X-Tenant-ID"| ctx["TenantContext (ThreadLocal)"]
  ctx --> svc["les services filtrent chaque requête par tenantId"]
```

`TenantContext` garde le `tenantId`, `connectorId`, `externalId` et `isErpSession` de la requête en cours ; `TenantFilter` le remplit. Un admin peut envoyer `X-Tenant-ID` pour agir dans un tenant ; un utilisateur tenant reste toujours sur son propre tenant.

## Classes importantes

| Classe | Rôle |
|---|---|
| `SecurityConfig` | Les règles ci-dessus + la chaîne de filtres JWT. |
| `TenantContext` | Tenant / connecteur / externalId de la requête (ThreadLocal) ; toutes les requêtes filtrées par tenant le lisent. |
| `TenantFilter` | Trouve le tenant de la requête et remplit `TenantContext`. |
| `DataInitializer` | Crée **seulement** le compte admin au premier démarrage. |
| `DataSourceConfig` | La datasource PostgreSQL du moteur. |
| `AsyncConfig` | Le pool de threads borné pour activer les tenants en parallèle. |
| `CorsConfig` / `JacksonConfig` / `PaginationConfig` | Règles CORS, ObjectMapper Jackson 3, taille de page maximale. |

## Fichiers

```txt
config/
  SecurityConfig, TenantContext, TenantFilter, DataInitializer,
  DataSourceConfig, AsyncConfig, CorsConfig, JacksonConfig, PaginationConfig
```

Documentation complète : [DOCUMENTATION/01-config](../../../../../../../../../DOCUMENTATION/01-config/).
