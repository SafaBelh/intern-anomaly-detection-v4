# 07 — Moteur d'import et de détection (`engine/`)

## En bref

Le moteur fait tout le travail d'une exécution : il lit les lignes de l'ERP, les transforme en documents, écarte les doublons, rattache chaque document à sa série, demande un score à Python, puis enregistre les documents, les anomalies et les alertes. Les règles de détection sont détaillées dans [`checks.md`](checks.md).

## Schéma — une exécution

```mermaid
flowchart TD
  A["1 · PipelineExecutor<br/>crée le PipelineRun"] --> B["2 · Réconciliation<br/>provisoire → définitif"]
  B --> C["3 · Curseur<br/>à partir d'où lire ?"]
  C --> D["4 · Adaptateur<br/>JDBC · CSV · API → lignes brutes"]
  D --> E["5 · Normaliseur<br/>ligne brute → document"]
  E --> F["6 · GroupQualifier<br/>retire les groupes inutilisables"]
  F --> G["7 · RunDocumentProcessor<br/>doublons · statuts · série"]
  G --> H["8 · DocumentScorer<br/>score Python → anomalies → alertes"]
  H --> I["9 · Enregistrement en lot"]
  I --> J["10 · MissingScanner<br/>documents attendus absents"]
  J --> K["11 · VolumeScanner<br/>pics de volume"]
  K --> L["12 · RunFinalizer<br/>compteurs · logs · curseur"]

  classDef py fill:#fef3c7,stroke:#d97706,color:#451a03
  class H py
```

## Fichiers clés

| Dossier / fichier | Rôle |
|---|---|
| [`executor/PipelineExecutor.java`](../../server/java-backend/src/main/java/com/anomaly/detection/engine/executor/PipelineExecutor.java) | Point d'entrée, transaction, gestion des erreurs |
| `executor/GenericPipelineRunExecutor.java` | Enchaîne les étapes |
| [`adapter/`](../../server/java-backend/src/main/java/com/anomaly/detection/engine/adapter/) | `JdbcAdapter`, `CsvAdapter`, `ApiAdapter`, `JdbcQueryBuilder`, `H2SqlWorkspace` |
| [`normalizer/DocumentNormalizer.java`](../../server/java-backend/src/main/java/com/anomaly/detection/engine/normalizer/DocumentNormalizer.java) | Ligne brute → `DocumentDTO` |
| [`run/`](../../server/java-backend/src/main/java/com/anomaly/detection/engine/run/) | Curseur, dédoublonnage, choix de la série, score, finalisation |
| [`python/PythonScriptRunner.java`](../../server/java-backend/src/main/java/com/anomaly/detection/engine/python/PythonScriptRunner.java) | Appelle les scripts Python |
| `resources/scripts/detect.py`, `compute_series.py` | Score des montants, calcul des séries |
| [`checks/`](../../server/java-backend/src/main/java/com/anomaly/detection/engine/checks/) | Règles de détection → [`checks.md`](checks.md) |

## Comment ça marche

**Lecture (adaptateurs)**
- Les trois sources donnent la même chose : une liste de lignes `colonne → texte`.
- JDBC : le SQL de l'admin est emballé et filtré (statuts, fenêtre de dates, curseur, tenant). Les dates sont passées en texte ISO `yyyy-mm-dd`.
- CSV : les fichiers sont chargés dans une base H2 en mémoire, et le même SQL tourne dessus.
- Base partagée : filtre `tenant_col = externalId`. Base isolée (URL propre au tenant) : pas de filtre.

**Curseur**
- Avec une colonne clé : curseur `(date, clé)`, ce qui lit exactement la suite, même avec plusieurs lignes le même jour.
- Sans clé : on reprend à la date max déjà importée. Si des documents provisoires existent, on revient en arrière jusqu'au plus ancien (366 jours max) pour voir s'ils sont devenus définitifs.

**Normalisation** — une ligne est gardée si elle a :

| Champ | Règle |
|---|---|
| Clé de groupe | construite à partir des colonnes de regroupement |
| Montant | lisible (`1 234,56`, `1,234.56`…) et **> 0** |
| Date | un des 7 formats (`yyyy-MM-dd`, `dd/MM/yyyy`…, format européen d'abord) |
| Fenêtre | entre `importStartDate` et `importEndDate` si elles sont définies |

Sinon, la ligne est écrite dans le journal avec sa raison exacte. Les colonnes en plus ne sont gardées (`extra_data`) que si elles sont déclarées dans `extraFields`.

**Groupes écartés** (`GroupQualifier`) : un document seul d'une vieille année, ou un groupe sans activité depuis plus de 3 ans (par rapport à la date la plus récente des données).

**Doublons et statuts** (`RunDocumentProcessor`)
- Même `source_key` dans le lot ou déjà en base → ignoré, ou mis à jour si l'ERP a changé le contenu.
- Statut absent de `allowedStatuses` → ignoré.
- Statut dans `provisionalStatuses` → document provisoire ; sinon définitif.
- Groupe sans série → nouvelle série `LEARNING` (tolérance 10 % / 10 jours).

**Score** (`DocumentScorer`)
- Un seul appel Python pour tout le lot (par paquets de 5 000).
- Le document devient `ANOMALY` si : score > 0, série `READY`, document pas plus ancien que la dernière date de la série, contrôle `AMOUNT` activé.
- Les alertes sont créées ensuite si score ≥ 60 (voir [10](../10-alert/)).

**Python**
- Bibliothèque standard uniquement (`json`, `math`, `sys`, `datetime`, `collections`) : il suffit d'un interpréteur Python 3.
- Les scripts sont copiés du JAR vers `/tmp/anomaly-scripts` au démarrage.
- Échange en JSON par l'entrée et la sortie standard, timeout 60 s, UTF-8 forcé.
- `python.engine.required=true` (par défaut) : si Python échoue, l'exécution est `FAILED` avec `engineError`. À `false` (dev), le contrôle de montant Java prend le relais.

**Journal des exécutions** (`ai_pipeline_run_logs`) — chaque décision a une catégorie : `NORMALIZATION`, `SINGLE_DOCUMENT_GROUP`, `INACTIVE_GROUP`, `STATUS_FILTER`, `IMPORT_DUPLICATE`, `SOURCE_RECONCILE`, `IMPORTED`. C'est là qu'on voit pourquoi un document a été gardé ou écarté.

**Fin d'une exécution**

| Cas | Statut |
|---|---|
| Rien de nouveau | `EMPTY` |
| Des lignes lues mais aucune valide | `FAILED` — « N lignes lues mais 0 valides… vérifiez les mappages » |
| Le reste | `SUCCESS` |

L'exécution est créée en `FAILED` au départ et passe en `SUCCESS` à la fin : un arrêt brutal laisse donc un statut juste.
