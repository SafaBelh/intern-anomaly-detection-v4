# engine — import et détection (le cœur)

## Ce que fait ce dossier

C'est dans `engine` qu'une exécution de pipeline a vraiment lieu : lire les lignes brutes d'une source, les transformer en documents typés, trouver ou créer les séries, les noter par rapport à leur profil, et lever des anomalies et des alertes. Le moteur ne dépend pas de la source et est piloté par la configuration : le même moteur sert tous les ERP et tous les types de documents.

## Le déroulé complet

```mermaid
flowchart TD
  cur["run/ImportCursorResolver — à partir d'où lire"] --> ad["adapter/ — lire les lignes brutes (JDBC/CSV/API)"]
  ad --> nm["normalizer/ — lignes brutes → DocumentDTO typés"]
  nm --> pr["run/RunDocumentProcessor — filtre de statut · doublons · trouver/créer la série"]
  pr --> sc["run/DocumentScorer — score python/ · série prête ? · alertes"]
  sc --> scan["run/MissingScanner · VolumeScanner — checks/ (niveau série)"]
  scan --> fin["run/RunFinalizer — compteurs + avance du curseur"]
  ex["executor/ orchestre tout ça"]
```

## Les sous-dossiers

| Sous-dossier | Contenu | Doc |
|---|---|---|
| `adapter/` | Le contrat de source : JDBC / CSV / API → une seule forme de ligne, SQL d'adaptateur + H2. | [ADAPTER_README](adapter/ADAPTER_README.md) |
| `normalizer/` | Lignes brutes → `Document` typé ; règles d'exclusion ; clé de groupe et clé budget. | [NORMALIZER_README](normalizer/NORMALIZER_README.md) |
| `record/` | `TypedRecordSupport` : les outils d'identité (clé de groupe, axe budget, résolution). | [RECORD_README](record/RECORD_README.md) |
| `join/` | Jointure en mémoire de plusieurs tables pour les sources CSV / API. | [JOIN_README](join/JOIN_README.md) |
| `run/` | Les étapes d'une exécution : formation des séries (LEARNING → READY), doublons, curseur, score, seuil d'alerte. | [RUN_README](run/RUN_README.md) |
| `checks/` | Les règles de détection (AMOUNT / MISSING / RHYTHM / VOLUME). | [CHECKS_README](checks/CHECKS_README.md) |
| `python/` | Le pont vers les calculs statistiques (`detect.py`, `compute_series.py`). | [PYTHON_README](python/PYTHON_README.md) |
| `executor/` | L'orchestrateur transactionnel d'une exécution (`PipelineExecutor`). | [EXECUTOR_README](executor/EXECUTOR_README.md) |

## Les idées clés

- **Une seule forme de ligne.** Chaque adaptateur renvoie `List<Map<String,String>>` ; la suite ne connaît pas le type de source.
- **La config est le mapping de l'ERP.** Regroupement, mapping, statuts, contrôles, type de document et fenêtre d'import sont dans `PipelineConfigDTO` : pas de Java propre à un ERP.
- **Apprendre avant de signaler.** Un nouveau groupe démarre une série LEARNING qui ne fait que collecter ; elle signale des anomalies une fois devenue READY.
- **Les calculs en Python, l'orchestration en Java.** Le score et le profil des séries sont calculés par `detect.py` / `compute_series.py` ; Java gère l'identité, l'enregistrement et le cycle de l'exécution.

Le moteur n'a pas d'endpoint HTTP : il est lancé par les exécutions de [pipeline](../pipeline/PIPELINE_README.md) et par les tâches planifiées. Documentation complète : [DOCUMENTATION/07-engine](../../../../../../../../../DOCUMENTATION/07-engine/).
