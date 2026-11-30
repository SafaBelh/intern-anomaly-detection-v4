# 16 — Outils partagés (`common/`)

## En bref

La base commune de tout le backend : la transformation des erreurs en réponses HTTP, les protections SQL, et quelques outils (JSON, nombres, textes).

## Schéma

```mermaid
flowchart LR
  subgraph exc["exception/"]
    GEH["GlobalExceptionHandler<br/>exception → code HTTP"]
    EX["exceptions typées<br/>NotFound · Conflict · Invalid…"]
  end
  subgraph util["util/"]
    SQL["SqlSelectGuard · SqlIdentifierValidator<br/>SqlDialect · JoinConditionValidator"]
    J["JsonUtil"]
    N["NumberUtil"]
    S["StringUtil"]
  end
```

## Fichiers clés

| Fichier | Rôle |
|---|---|
| [`exception/GlobalExceptionHandler.java`](../../server/java-backend/src/main/java/com/anomaly/detection/common/exception/GlobalExceptionHandler.java) | Transforme toutes les erreurs en JSON uniforme |
| [`util/SqlSelectGuard.java`](../../server/java-backend/src/main/java/com/anomaly/detection/common/util/SqlSelectGuard.java) | Vérifie qu'un SQL est un `SELECT` en lecture seule |
| `util/SqlIdentifierValidator.java` | Vérifie un nom de colonne / table |
| [`util/JsonUtil.java`](../../server/java-backend/src/main/java/com/anomaly/detection/common/util/JsonUtil.java) | Lecture / écriture JSON avec valeur de repli |
| [`util/NumberUtil.java`](../../server/java-backend/src/main/java/com/anomaly/detection/common/util/NumberUtil.java) | Lecture des montants (`parseFlexibleAmount`), arrondi (`round2`) |
| `util/StringUtil.java` | `firstNonBlank`, `trimOrNull`, `putIfPresent` |

## Comment ça marche

**Les erreurs** — toutes les réponses d'erreur ont la même forme :

```json
{ "status": 404, "error": "Not Found", "message": "...", "timestamp": "2026-..." }
```

| Exception | Code |
|---|---|
| `InvalidCredentialsException` | 401 |
| `AccessDeniedException`, `SecurityException`, `AccountDisabledException` | 403 |
| `*NotFoundException` (tenant, pipeline, série, alerte, document, anomalie) | 404 |
| `InvalidDocumentException`, `IllegalArgumentException`, erreurs de validation | 400 |
| `ConflictException`, `DataIntegrityViolationException` | 409 |
| `ResponseStatusException` | son propre code (ex. 401 / 403 des widgets) |
| autres erreurs | 500 « Internal server error » |

- Les erreurs de contrainte de la base deviennent des messages lisibles, par exemple « Un connecteur avec ce nom existe déjà ».
- Les erreurs 5xx sont écrites avec la stack trace dans les logs ; les 4xx en une ligne.

**Les protections SQL** — utilisées partout où le backend lit la base d'un ERP :

| Outil | Vérifie |
|---|---|
| `SqlSelectGuard` | une seule instruction `SELECT` / `WITH`, commentaires retirés, mots interdits (`insert`, `update`, `delete`, `drop`, `into`…) refusés |
| `SqlIdentifierValidator` | un nom de colonne respecte `^[a-zA-Z_]\w*$` et n'est pas un mot réservé |
| `SqlDialect` | met les bons guillemets selon la base |
| `JoinConditionValidator` | une jointure est une égalité simple |

Les valeurs, elles, sont toujours passées en paramètres (`?`).

**JSON** — `JsonUtil.read(json, type, valeurDeRepli)` renvoie la valeur de repli si le JSON ne se lit pas. Un champ JSON abîmé ne bloque donc jamais toute une requête.

**Montants** — `parseFlexibleAmount` accepte les formats des ERP : `1 234,56`, `1,234.56`, `(500)`.
