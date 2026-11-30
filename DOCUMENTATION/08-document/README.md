# 08 — Document (`document/`)

## En bref

Un **document** est un enregistrement métier venant de l'ERP : une facture, une commande, ou autre. Tous les documents de tous les ERP sont dans **une seule table**, `ai_documents`. Le moteur ne regarde que trois choses : le montant, la date et le groupe. C'est ce qui permet d'accepter n'importe quel ERP sans changer le code.

## Schéma

```mermaid
flowchart TD
  subgraph FIXED["Colonnes fixes — utilisées par le moteur"]
    A["amount · document_date · group_key"]
    S["status · is_final · ignored"]
    K["source_key · budget_axis_key · record_type"]
  end
  subgraph FLEX["extra_data — le reste, en JSON"]
    E["{ sercbu: C001, serart: A001, fournisseur: ACME … }"]
  end
  FLEX -->|"selon la config du connecteur"| K2["group_key et budget_axis_key<br/>sont calculés à partir de ces champs"]
```

```mermaid
stateDiagram-v2
  [*] --> ACTIVE: importé, normal
  [*] --> ANOMALY: score > 0
  [*] --> UNMATCHED: série pas encore prête
  [*] --> DUPLICATE
  [*] --> SKIPPED
  UNMATCHED --> ACTIVE: renoté plus tard
  UNMATCHED --> ANOMALY
  ACTIVE --> NOISE: écarté du profil
  ANOMALY --> TREATED: confirmé / ignoré
  ANOMALY --> ACTIVE: rejeté (faux positif)
```

## Fichiers clés

| Fichier | Rôle |
|---|---|
| [`entity/Document.java`](../../server/java-backend/src/main/java/com/anomaly/detection/document/entity/Document.java) | La table, ses 6 index, la clé de repli `fingerprint` |
| [`enums/DocumentStatus.java`](../../server/java-backend/src/main/java/com/anomaly/detection/document/enums/DocumentStatus.java) | Les statuts |
| [`enums/RecordType.java`](../../server/java-backend/src/main/java/com/anomaly/detection/document/enums/RecordType.java) | `INVOICE`, `COMMANDE`, `OTHER` |
| [`dto/DocumentDTO.java`](../../server/java-backend/src/main/java/com/anomaly/detection/document/dto/DocumentDTO.java) | Objet de transport du moteur (document + profil de la série + verdict) |
| [`repository/DocumentRepository.java`](../../server/java-backend/src/main/java/com/anomaly/detection/document/repository/DocumentRepository.java) | Requêtes et mises à jour en masse |
| `web/DocumentController.java`, `web/AdminDocumentController.java` | Lecture seule : `/documents`, `/admin/documents` |

## Comment ça marche

**Les statuts**

| Statut | Sens |
|---|---|
| `ACTIVE` | Normal, compte dans le profil de la série |
| `ANOMALY` | Noté comme s'écartant de la normale |
| `UNMATCHED` | Arrivé avant que sa série soit prête ; renoté quand elle passe `READY` |
| `NOISE` | Valeur aberrante, exclue du calcul du profil |
| `DUPLICATE` | Même `source_key` déjà importée |
| `SKIPPED` | Filtré ou non valide |
| `TREATED` | Une personne a clos le sujet |
| `REJECTED` | Rejeté côté ERP |

**Provisoire ou définitif** — `is_final` vient des statuts configurés sur le pipeline (ex. `BROUILLON` = provisoire, `COMPTABILISE` = définitif). Les séries apprennent en priorité sur les documents définitifs.

**La clé `source_key`**
- C'est l'identité du document pour le dédoublonnage.
- Si l'ERP ne fournit pas de clé, elle est calculée : groupe + montant + date (séparés par un caractère invisible `0x1F`). Deux documents identiques sur ces trois valeurs sont alors considérés comme un seul.

**Commandes** — les commandes sont aussi des documents, avec `record_type = COMMANDE`. Il n'y a pas de table à part.

**Index** — `tenant_id`, `group_key`, `budget_axis_key`, `document_date`, `pipeline_id`, `source_key`.

**Routes** — les documents sont en lecture seule en HTTP : ils sont créés par le moteur et modifiés par le moteur ou par le retour utilisateur.

| Route | Accès |
|---|---|
| `GET /api/documents`, `/documents/{id}` | `TENANT` ou `ADMIN` (Explorateur) |
| `GET /api/admin/documents`, `/admin/documents/tenant/{id}` | `ADMIN` |
