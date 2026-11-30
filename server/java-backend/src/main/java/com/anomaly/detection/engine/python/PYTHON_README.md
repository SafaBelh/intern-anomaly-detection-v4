# engine/python — le moteur statistique (pont Java ⇄ Python)

## Ce que fait ce sous-dossier

Les statistiques (construire le profil d'une série et noter un document) tournent dans **deux petits scripts Python**, et ce dossier est le pont qui les appelle. Le backend écrit une requête en JSON sur l'**entrée standard** d'un process Python et lit le résultat sur sa **sortie standard**. Les scripts n'utilisent que la **bibliothèque standard** Python (ni numpy ni pandas) : l'image Docker n'a besoin que de `python3`.

```mermaid
flowchart LR
  J["Java (DetectionService / SeriesService)"] --> R["PythonScriptRunner"]
  R -->|"JSON sur stdin"| P["python3 detect.py / compute_series.py"]
  P -->|"JSON sur stdout"| R
  R --> J
```

| Fichier | Rôle |
|---|---|
| `PythonScriptRunner.java` | Trouve l'exécutable Python et lance un script (stdin / stdout, timeout, erreurs). |
| `PythonScriptExtractor.java` | Copie les scripts `.py` du JAR vers un dossier temporaire au démarrage. |
| `DetectRequest / DetectResponse` | Les formats Java de l'entrée / sortie de `detect.py`. |
| `SeriesComputeRequest / SeriesComputeResponse` | Les formats Java de l'entrée / sortie de `compute_series.py`. |
| *(resources)* `scripts/detect.py` | Note un ou plusieurs documents par rapport à un profil. |
| *(resources)* `scripts/compute_series.py` | Construit les profils des séries à partir des documents. |

## Le pont — `PythonScriptRunner`

**Trouver Python** (`resolvePythonExecutable`) : essaie `PYTHON_EXECUTABLE`, puis `python` / `py` / `python3` dans le `PATH`, puis les emplacements Windows habituels. Les raccourcis du Microsoft Store (`WindowsApps`) sont ignorés, et le chemin est vérifié (pas de caractères spéciaux du shell).

**Lancer un script** (`runScript`) : `ProcessBuilder(exécutable, script)`, avec `PYTHONUTF8=1` et `PYTHONIOENCODING=utf-8` (les accents passent sans problème). La requête JSON est écrite sur stdin, stdout et stderr sont lus sur des threads séparés, le timeout `python.scripts.timeout-seconds` (60 s) est appliqué, et un code de sortie non nul ou une sortie vide donne une erreur.

**Les points d'entrée** :
- `detect(request)` / `detectBatch(requests)` → `detect.py` ;
- `computeSeries(request)` → `compute_series.py`.

**Moteur obligatoire** : `python.engine.required` (**true** par défaut) : un échec Python lève `PythonEngineException` et l'exécution échoue clairement. À `false` (développement local), `detect` renvoie un score 0 et `computeSeries` une série vide.

| Fonction | Rôle |
|---|---|
| `PythonScriptRunner.detectBatch(requests)` | Note un lot de documents en un seul appel (utilisé par `DocumentScorer`). |
| `PythonScriptRunner.computeSeries(request)` | Construit les profils (utilisé à la construction des séries). |
| `PythonScriptRunner.resolvePythonExecutable()` | Recherche fiable de l'interpréteur. |
| `PythonScriptRunner.runScript(name, stdinJson)` | Lancement du process + UTF-8 + timeout + erreurs. |
| `PythonScriptExtractor.getScriptPath(name)` | Chemin du script copié sur le disque. |

## `detect.py` — noter un document

`score_one` → `detect_amount` compare le montant à une moyenne de référence :

- la référence est le `mu` de la série, ou, si `use_seasonality` est actif et qu'une moyenne existe pour le mois, **la moyenne de ce mois** (`get_reference_mu`) ;
- bande de tolérance `[mu·(1−tol%), mu·(1+tol%)]` ; dans la bande → score **0** ;
- en dehors → `score = 60 + (dépassement / largeur) · 25`, plafonné à 100 ;
- gravité : `> 85` CRITIQUE, `> 60` ALERTE, sinon OK ;
- renvoie `score, severity, anomaly_type ("AMOUNT"), explanation, reference_mu, min/max_acceptable, seasonal`.

C'est **la même formule** que `AmountCheck` en Java (voir [engine/checks](../checks/CHECKS_README.md)).

## `compute_series.py` — construire un profil

L'entrée, ce sont les documents d'un groupe (Java a déjà calculé la `group_key`). Pour chaque groupe, `build_series` :

1. **Regroupe par montant** (`recursive_gap_split`) : coupe là où un écart entre montants ressort nettement (`> 2,2 × écart médian`). Les groupes d'au moins 3 documents sont **stables** ; les plus petits sont écartés comme **bruit**. Plusieurs groupes stables sous une même clé sont signalés comme plusieurs niveaux de montant (`cluster_message`).
2. **Statistiques des montants** gardés : `n`, `mu` (moyenne), `sigma` (écart-type d'échantillon), `cv = sigma/mu`.
3. **Rythme** : les dates triées, puis **l'écart médian en jours** (`median_gap_days`).
4. **Saisonnalité** : `use_seasonality` est vrai quand la dispersion moyenne à l'intérieur des mois est faible par rapport à la dispersion globale (`avg_monthly_std / overall_std < 0.7`) ; `monthly_mu` contient la moyenne de chaque mois.
5. **Indicateurs de qualité** affichés dans l'interface : `low_volume` (`n < 15`), `high_cv` (`cv > 0.4`), `cluster_detected` ; plus la liste des documents écartés (bruit) et actifs.

Le résultat correspond à l'entité `Series` (mu / sigma / cv / median_gap_days / monthly_mu / use_seasonality / état) : c'est ce qui fait passer une série LEARNING en profil READY. Voir [engine/run](../run/RUN_README.md).

Pas d'endpoint : ces classes et scripts sont appelés par `series/service/DetectionService` et la construction des séries.
