# document — le document générique

## Ce que fait ce module

Toutes les lignes importées deviennent **le même type d'enregistrement** : un `Document`. Qu'il s'agisse d'une facture ou d'une commande, la normalisation lui donne la même forme (montant, date, statut, clé de groupe, clé d'axe budget, champs en plus). La différence se fait avec **`record_type`** (`INVOICE` / `COMMANDE` / `OTHER`).

Il y a **une seule table** (`ai_documents`) : un nouveau type de document demande de la configuration, pas une nouvelle table. L'Explorateur, les séries, les anomalies, les alertes et le budget lisent tous `Document`.

```mermaid
flowchart LR
  N[DocumentNormalizer] --> D[("ai_documents · record_type")]
  D --> C["/documents · /admin/documents"] --> UI["Explorateur / tableaux de bord"]
```

## Endpoints

Tous sous `/api`. `/documents` est limité au tenant ; `/admin/documents` demande le rôle `ADMIN`.

### `DocumentController` — `/documents` (tenant)

| Méthode | Chemin | Paramètres | Renvoie | Rôle |
|---|---|---|---|---|
| GET | `/api/documents` | `status`, `pipelineId`, `recordType`, `budgetAxisKey`, page (20) | `Page<DocumentDTO>` | La liste de l'Explorateur, filtrée. |
| GET | `/api/documents/{id}` | — | `DocumentDTO` | Un document. |
| GET | `/api/documents/summary` | `pipelineId` | `Map<String,Long>` | Nombre de documents par statut. |

### `AdminDocumentController` — `/admin/documents` (`ADMIN`)

| Méthode | Chemin | Renvoie | Rôle |
|---|---|---|---|
| GET | `/api/admin/documents` | `Page<DocumentDTO>` | Tous les documents, tous tenants confondus. |
| GET | `/api/admin/documents/{id}` | `DocumentDTO` | Un document (admin). |
| GET | `/api/admin/documents/tenant/{tenantId}` | `Page<DocumentDTO>` | Les documents d'un tenant. |

## Fonctions importantes

| Fonction | Rôle |
|---|---|
| `DocumentService.getDocumentsByTenant(tenantId, pipelineId, status, recordType, budgetAxisKey, pageable)` | La requête filtrée de l'Explorateur. |
| `Document.fingerprint(groupKey, amount, date)` | La clé source de secours pour le dédoublonnage, quand la source n'a pas de clé naturelle. |

## Fichiers

```txt
document/
  entity/Document, enums/(DocumentStatus, RecordType)
  dto/DocumentDTO, mapper/DocumentMapper, repository/DocumentRepository
  service/DocumentService
  web/DocumentController, AdminDocumentController
```

Documentation complète : [DOCUMENTATION/08-document](../../../../../../../../../DOCUMENTATION/08-document/).
