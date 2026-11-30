# engine/run — comment une exécution transforme des lignes en séries, anomalies et alertes

## Ce que fait ce sous-dossier

C'est ici que l'import se fait vraiment. À partir des `DocumentDTO` normalisés ([normalizer](../normalizer/NORMALIZER_README.md)), pour chaque document : est-il nouveau ? à quelle série appartient-il ? faut-il créer une série ? est-ce une anomalie ? mérite-t-il une alerte ? Puis on enregistre documents, séries, anomalies et alertes, et on avance le curseur pour que l'exécution suivante ne voie que les nouvelles données.

```mermaid
flowchart TD
  cur["ImportCursorResolver<br/>à partir d'où lire ?"] --> fetch["lecture par l'adaptateur"]
  fetch --> norm["DocumentNormalizer"]
  norm --> proc["RunDocumentProcessor.process<br/>statut · doublons · trouver/créer la série"]
  proc -->|"pas encore de série"| learn["crée une série LEARNING · collecte, sans noter"]
  proc -->|"série trouvée"| score["DocumentScorer.score<br/>score Python · série prête ? · alertes"]
  score --> scan["MissingScanner · VolumeScanner<br/>contrôles au niveau de la série"]
  scan --> fin["RunFinalizer<br/>compteurs + avance du curseur"]
```

## Où commence la lecture — `ImportCursorResolver`

`resolve(pipeline, tenantId, config)` choisit la date `since` à partir de laquelle l'adaptateur lit :
- avec une **clé source**, curseur incrémental à partir de `pipeline.lastCursorDate` (+ `lastCursorKey`) ;
- sinon, `since` = la date de document la plus récente déjà enregistrée ;
- si le pipeline suit des statuts **provisoires**, `since` recule jusqu'au plus vieux document provisoire (366 jours maximum), pour relire les documents passés de provisoire à définitif.

## Le cœur — `RunDocumentProcessor.process`

Pour chaque `DocumentDTO`, dans l'ordre :

```mermaid
flowchart TD
  s["DocumentDTO"] --> sk["clé source (sinon empreinte groupe + montant + date)"]
  sk --> sf{"statut autorisé ?"}
  sf -->|non| skipStatus["ÉCARTÉ : STATUS_FILTER"]
  sf -->|oui| pf["provisoire / définitif → finalFlag + date de réception / validation"]
  pf --> bd{"déjà vu dans ce lot ?"}
  bd -->|oui| skipDup1["ÉCARTÉ : doublon dans le lot"]
  bd -->|non| ex{"existe déjà (clé source) ?"}
  ex -->|"oui, modifié"| rec["SOURCE_RECONCILE : met à jour le document + lastValidatedDate de la série"]
  ex -->|"oui, identique"| skipDup2["ÉCARTÉ : existe déjà"]
  ex -->|non| rs{"série trouvée ?"}
  rs -->|non| newlearn["crée une série LEARNING + enregistre le document (IMPORTED, sans score)"]
  rs -->|oui| tosc["ajouté à toScore"]
```

- **Filtre de statut** : si le pipeline déclare une colonne de statut et des statuts autorisés, les autres lignes sont écartées (`STATUS_FILTER`).
- **Provisoire ou définitif** : un statut de `provisionalStatuses` donne `finalFlag = false` (+ `receivedDate`) ; un statut de `finalStatuses` donne `finalFlag = true` (+ `validationDate`).
- **Doublons** : deux niveaux via `DeduplicationIndex` : dans le lot en cours (`seenSourceKeysInBatch`) et dans les documents déjà enregistrés (`existingBySourceKey`). C'est le contrôle `DUPLICATE`.
- **Mise à jour par clé source** : si le document existe déjà et que quelque chose a changé (`hasStoredDifference` : groupe / montant / date / statut / définitif), il est **mis à jour** (passage provisoire → définitif) ; sinon il est écarté comme doublon.
- **Série** : `SeriesResolver.resolveSeriesInMemory` cherche la série ; s'il n'y en a pas, une **série LEARNING** est créée et le document est enregistré **sans être noté**.

## Comment une série se forme — `SeriesResolver`

La première fois qu'un document arrive dans un groupe sans série, `createLearningSeries` en crée une à l'état **`LEARNING`**, avec `n = 0`, `mu = 0`, `sigma = 0` et la tolérance du pipeline. Une série LEARNING *collecte* des documents mais ne signale pas d'anomalie (il n'y a pas encore de profil).

Un document correspond à une série si ces trois éléments correspondent ensemble :
1. la `groupKey` (ex. `supplier_code=SUP001|cost_center=CC-NORTH`) ;
2. le `groupLabel` (seulement si `label` fait partie du regroupement) ;
3. les **dimensions en plus** (`buildGroupKeyExtrasMap` + `extrasMatch`).

La série passe **`READY`** quand son profil est construit (`SeriesService.confirm` → `compute_series.py` : μ / σ / rythme / saisonnalité). Ensuite, `PostImportRescorer` note les documents qui avaient été seulement collectés.

| Fonction | Rôle |
|---|---|
| `SeriesResolver.createLearningSeries(...)` | Crée une série LEARNING pour un nouveau groupe. |
| `SeriesResolver.resolveSeriesInMemory(...)` | Trouve la série d'un document (clé + libellé + dimensions). |
| `SeriesResolver.buildGroupKeyExtrasMap / extrasMatch` | L'identité par dimensions, qui évite de mélanger des flux différents. |
| `DeduplicationIndex.fromExisting(...)` | Construit l'index de dédoublonnage (existants + provisoires + lot). |
| `RunDocumentProcessor.hasStoredDifference(...)` | Repère un vrai changement → mise à jour par clé source. |

## Le score — `DocumentScorer.score`

Les documents rattachés à une série (`toScore`) sont notés **en un seul lot** par Python (`DetectionService.buildRequest` + `scoreBatch`, voir [engine/python](../python/PYTHON_README.md)). Pour chaque résultat :

- Le document devient une **anomalie seulement si** `score > 0` **et** il n'est pas plus ancien que la dernière date de la série **et** la série est **`READY`** **et** le contrôle `AMOUNT` est activé.
- Le document est enregistré (`ANOMALY` ou `ACTIVE`), et les dates de la série (`lastDate`, `lastReceivedDate`, `lastValidatedDate` pour les définitifs) avancent.
- Les documents signalés deviennent des `Anomaly`, puis `AlertService` décide s'ils deviennent des **alertes** (score ≥ 60).

| Fonction | Rôle |
|---|---|
| `DocumentScorer.score(...)` | Note le lot, applique les conditions, enregistre documents / anomalies, crée les alertes. |
| `DocumentScorer.checkEnabled(config, "AMOUNT")` | Respecte les `enabledChecks` du pipeline. |
| `DocumentScorer.ScoringContext` | Le triplet (dto, série, doublon ?) passé au score. |

## Le reste du dossier

| Fichier | Rôle |
|---|---|
| `DocumentFactory` | Construit une entité `Document` à partir d'un `DocumentDTO`. |
| `MissingScanner` | Lance le contrôle `MISSING` sur les séries : documents en retard. |
| `VolumeScanner` | Lance le contrôle de volume saisonnier sur les séries. |
| `PostImportRescorer` | Après la construction d'une série, note les documents collectés pendant LEARNING et affine le rythme. |
| `ProvisionalReconciler` | Met à jour les documents provisoires disparus ou devenus définitifs. |
| `GroupQualifier` | Retire les groupes inutilisables (document seul ancien, groupe inactif depuis 3 ans). |
| `RunContext` | Garde l'état de l'exécution entre les étapes. |
| `RunFinalizer` | Écrit les compteurs finaux et avance le curseur du pipeline. |
| `RunLogFactory` | Crée les lignes `PipelineRunLog` (IMPORTED / SKIPPED / mise à jour) du rapport d'exécution. |

Pas d'endpoint : tout est orchestré par [engine/executor](../executor/EXECUTOR_README.md) (`PipelineExecutor`).
