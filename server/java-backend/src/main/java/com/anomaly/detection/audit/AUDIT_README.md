# audit — le journal d'audit

## Ce que fait ce module

`audit` est un journal où l'on **ajoute** les actions importantes (on n'y modifie rien). N'importe quelle partie de l'application, ou l'interface, peut enregistrer une entrée avec une `action`, un `detail` (facultatif) et un `actor`. Chaque entrée est datée et liée à un tenant. Un tenant ne lit que ses propres entrées ; l'admin du moteur voit tout.

```mermaid
flowchart LR
  X["Interface / services"] -->|"POST /audit"| R[AuditLogRepository] --> T[(table AuditLog)]
  T -->|"GET /audit"| V["tenant : les siennes · admin : toutes"]
```

## Endpoints

Tous sous `/api`. Le contexte tenant (`X-Tenant-ID`) limite la lecture pour les non-admins.

### `AuditLogController` — `/audit`

| Méthode | Chemin | Corps / Paramètres | Renvoie | Rôle |
|---|---|---|---|---|
| POST | `/api/audit` | `{ action (obligatoire), detail, actor }` | `201 AuditLog` | Enregistre une entrée (champs coupés à 255 / 1000 / 120 caractères). |
| GET | `/api/audit` | page (100 par défaut) | `Page<AuditLog>` | Les entrées, les plus récentes d'abord : **toutes** pour un admin, **celles du tenant** sinon. |

## Fonctions importantes

| Fonction | Rôle |
|---|---|
| `AuditLogController.create(body)` | Vérifie `action`, ajoute le tenant, coupe les champs trop longs, enregistre. |
| `AuditLogController.list(pageable)` | Choisit la requête admin (tout) ou tenant selon les droits de l'appelant. |
| `AuditLogRepository.findAllByTenantIdOrderByCreatedAtDesc / findAllByOrderByCreatedAtDesc` | Les deux requêtes (tenant et admin). |

## Fichiers

```txt
audit/
  AuditLogRepository        requêtes (tenant + admin)
  entity/AuditLog           la table du journal
  web/AuditLogController    POST création + GET liste
```

Documentation complète : [DOCUMENTATION/15-audit](../../../../../../../../../DOCUMENTATION/15-audit/).
