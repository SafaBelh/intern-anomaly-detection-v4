# engine/executor — l'orchestrateur d'une exécution

## Ce que fait ce sous-dossier

C'est le point d'entrée d'une exécution de pipeline. Il place l'exécution dans une transaction, crée une ligne `PipelineRun`, prépare la config, puis passe la main à l'orchestrateur des étapes, qui pilote les classes de [run](../run/RUN_README.md). Tous les imports (planifiés, manuels ou par API) passent par ici.

| Fichier | Rôle |
|---|---|
| `PipelineExecutor.java` | Enveloppe transactionnelle : crée la ligne d'exécution, prépare la config, lance, enregistre le résultat. |
| `GenericPipelineRunExecutor.java` | Enchaîne les étapes dans l'ordre (curseur → lecture → normalisation → traitement → score → contrôles → finalisation). |

## `PipelineExecutor.execute(pipeline, tenantId)`

```mermaid
flowchart TD
  e["execute(pipeline, tenantId)"] --> act{"pipeline actif ?"}
  act -->|non| stop["erreur : inactif"]
  act -->|oui| rec["crée le PipelineRun (FAILED tant que pas terminé)"]
  rec --> cfg["deserializeConfig (JSON → PipelineConfigDTO)"]
  cfg --> iso["applyIsolatedSourceDb (base source propre au tenant)"]
  iso --> run["GenericPipelineRunExecutor.execute(...)"]
  run --> ok["PipelineRun avec compteurs + curseur avancé"]
```

- **`@Transactional`** : toute l'exécution est validée ou annulée ensemble.
- La ligne d'exécution est créée en `FAILED` et passe en succès seulement à la fin : un arrêt brutal ne laisse jamais une exécution qui a l'air réussie.
- **`deserializeConfig`** lit le `configJson` du pipeline dans un `PipelineConfigDTO`.
- **`applyIsolatedSourceDb`** : si la connexion ERP du tenant a sa propre `sourceJdbcUrl`, la config pointe vers cette base et le filtre sur la colonne tenant est retiré (les données du tenant sont déjà séparées).
- **Erreurs** : une `PythonEngineException` (moteur Python obligatoire indisponible) marque l'exécution en échec et est relancée telle quelle ; toute autre exception est emballée dans `PipelineExecutionException`. Dans les deux cas, l'erreur est enregistrée sur le `PipelineRun`.

Les méthodes `rescoreUnmatched` et `refineSeriesPostDetection` (`@Transactional`) délèguent à `PostImportRescorer` : après la construction du profil d'une série, elles renotent les documents qui n'avaient été que collectés pendant la phase LEARNING.

## Fonctions importantes

| Fonction | Rôle |
|---|---|
| `PipelineExecutor.execute(pipeline, tenantId)` | Le point d'entrée unique ; gère la transaction, la ligne d'exécution et les erreurs. |
| `PipelineExecutor.applyIsolatedSourceDb(...)` | Fait pointer un pipeline vers la base source propre au tenant. |
| `PipelineExecutor.rescoreUnmatched / refineSeriesPostDetection` | Renotation après la construction des séries. |
| `GenericPipelineRunExecutor.execute(...)` | Lance les étapes d'import et de détection (voir [run](../run/RUN_README.md)). |

Pas d'endpoint HTTP : `pipeline/service/PipelineAutomationService` et les tâches planifiées appellent `execute`.
