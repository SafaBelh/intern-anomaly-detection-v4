# engine/checks — les règles de détection

## Ce que fait ce sous-dossier

Un **contrôle** est une règle de détection. Les règles qui tournent sur un pipeline viennent de la configuration : `PipelineConfigDTO.enabledChecks` liste les règles (`AMOUNT`, `DUPLICATE`, `MISSING`, `VOLUME` ; vide = toutes). Chaque règle est un petit `@Component` qui implémente `DetectionCheck`.

```mermaid
flowchart TD
  cfg["config.enabledChecks"] --> pick{"quelles règles ?"}
  pick --> row["Contrôles ROW<br/>notent un document"]
  pick --> per["Contrôles SERIES_PERIOD<br/>regardent une série dans le temps"]
  row --> AC["AmountCheck"]
  per --> MC["MissingDocumentCheck"]
  per --> RC["RhythmCheck"]
  per --> SC["SeasonalSpikeCheck"]
```

## Le contrat — `DetectionCheck`

```java
String name();          // "AMOUNT" | "MISSING" | "RHYTHM" | "VOLUME"
Category category();    // ROW  ou  SERIES_PERIOD
```

- **`ROW`** : compare un document au profil de sa série (pendant le score, document par document).
- **`SERIES_PERIOD`** : regarde une série entière dans le temps (dans les scanners de l'exécution). Voir [engine/run](../run/RUN_README.md).

| Fichier | name() | Catégorie | Produit |
|---|---|---|---|
| `DetectionCheck.java` | — | — | l'interface (nom + catégorie) |
| `AmountCheck.java` | AMOUNT | ROW | un score `DetectResponse` pour un document |
| `MissingDocumentCheck.java` | MISSING | SERIES_PERIOD | une `Anomaly` quand un document attendu est en retard |
| `RhythmCheck.java` | RHYTHM | SERIES_PERIOD | des `Anomaly` pour les documents arrivés trop tôt |
| `SeasonalSpikeCheck.java` | VOLUME | SERIES_PERIOD | des anomalies de volume / montant par rapport à la même période les années précédentes |

> Les doublons (`DUPLICATE`) sont gérés par `engine/run/DeduplicationIndex` (clé = groupe + montant + date). `RhythmCheck` ignore les doublons exacts.

## AmountCheck (ROW) — « ce montant est-il normal ? »

`score(DetectRequest req)` compare le montant au `mu` de la série :

- Si `useSeasonality` est actif et qu'une moyenne existe pour le mois du document, ce **`mu` du mois** remplace le `mu` global.
- Bande de tolérance : `min = mu·(1 − tol%)`, `max = mu·(1 + tol%)` (10 % par défaut).
- **Dans la bande → score 0** (OK). En dehors : `score = 60 + (dépassement / (mu·tol%)) · 25`, plafonné à 100.
- **Gravité** : `> 85` CRITIQUE, `> 60` ALERTE, sinon OK.
- Remplit `referenceMu`, `maxAcceptable`, `anomalyType = AMOUNT` et une explication en français.

`AmountCheck` utilise les mêmes formats `DetectRequest` / `DetectResponse` que le moteur Python (voir [engine/python](../python/PYTHON_README.md)).

## MissingDocumentCheck (SERIES_PERIOD) — « un document attendu n'est pas arrivé »

`evaluate(series, today, tenantId)` :
- `lastReceipt` = la réception la plus récente (`lastReceivedDate` → `lastValidatedDate` → `lastDate`) ;
- `nextExpected = lastReceipt + medianGapDays` ; `deadline = nextExpected + toleranceDays` ;
- après la date limite → `Anomaly` **MISSING**, score **100**, **CRITIQUE**, avec une explication qui donne la date attendue, la dernière réception et l'écart habituel ;
- rien s'il n'y a pas d'historique ou pas de rythme connu.

## RhythmCheck (SERIES_PERIOD) — « arrivé trop tôt pour être le suivant »

`evaluate(series, documents, tenantId, alreadyAnomaly)` :
- rythme attendu `gap = medianGapDays` (30 par défaut) ; `minSpacingDays = gap − toleranceDays` (tolérance 10 par défaut) ;
- parcourt les documents par date ; un document **plus proche que `minSpacingDays`** du dernier document normal, **et qui n'est pas un doublon exact**, devient `RHYTHM_EXTRA`, score **90**, CRITIQUE, statut `ANOMALY` ;
- les documents qui ont déjà une anomalie sont sautés ; les documents signalés sont modifiés en mémoire et enregistrés en lot par l'appelant. `rhythmLabelFr` nomme le rythme (hebdomadaire / mensuelle / trimestrielle / annuelle).

## SeasonalSpikeCheck (SERIES_PERIOD) — « volume inhabituel pour cette période »

Compare le **nombre** et le **montant** des documents de la période à la même période des années précédentes. Avec au moins deux années d'historique, calcule `countZ` / `amountZ` (z-scores par rapport à l'écart-type historique) et lève une anomalie VOLUME quand l'écart est significatif.

| Fonction | Rôle |
|---|---|
| `AmountCheck.score(DetectRequest)` | Score du montant d'un document (bande + échelle 60–100 + gravité). |
| `MissingDocumentCheck.evaluate(series, today, tenantId)` | Retard à partir du rythme + tolérance. |
| `RhythmCheck.evaluate(...)` | Arrivée trop tôt, doublons exacts exclus. |
| `SeasonalSpikeCheck.evaluate(...)` | Écart saisonnier de volume / montant (z-scores). |
| `DetectionCheck.category()` | Dit si une règle note des lignes ou des séries entières. |

Pas d'endpoint : ces classes sont appelées par le score et les scanners de [engine/run](../run/RUN_README.md). Documentation complète : [DOCUMENTATION/07-engine/checks.md](../../../../../../../../../../DOCUMENTATION/07-engine/checks.md).
