# series — les profils statistiques et les anomalies

## Ce que fait ce module

Une **série** est le profil statistique d'un flux récurrent : sa moyenne, sa dispersion, son rythme, sa saisonnalité et son état. Une **anomalie** est un écart détecté par rapport à ce profil.

Ce module permet de prévisualiser et construire les séries (avec `compute_series.py`), de choisir automatiquement le regroupement, de régler chaque série, de voir sa prévision et de consulter les anomalies. La façon dont les séries se *forment et sont notées* pendant l'import est dans [engine/run](../engine/run/RUN_README.md) ; les calculs sont dans [engine/python](../engine/python/PYTHON_README.md).

```mermaid
flowchart LR
  imp["documents importés"] --> bp["POST /series/build/fresh (aperçu)"]
  bp --> cf["POST /series/auto-confirm → compute_series.py"]
  cf --> S[("Series : μ / σ / rythme / saisonnalité, READY")]
  S --> det["détection"] --> AN[(Anomalies)]
  AN --> aq["/anomalies"]
```

## Endpoints

Tous sous `/api`, limités au tenant.

### `SeriesController` — `/pipelines/{pipelineId}/series`

| Méthode | Chemin | Corps | Renvoie | Rôle |
|---|---|---|---|---|
| POST | `.../series/build/fresh` | `BuildPreviewRequest` | `Page<SeriesDTO>` | Aperçu des séries calculées à neuf. |
| POST | `.../series/auto-select` | — | `AutoGroupingResultDTO` | Propose le meilleur regroupement. |
| POST | `.../series/auto-confirm` | — | `List<SeriesDTO>` | Choisit le regroupement, puis construit et enregistre les profils (passage à READY). |
| PUT | `.../series/{seriesId}/config` | `SeriesConfigRequest` | `SeriesDTO` | Règle la tolérance %, la tolérance en jours, le début de prévision, l'activation. |
| GET | `.../series` | — | `Page<SeriesDTO>` | Les séries du pipeline. |
| GET | `.../series/{seriesId}` | — | `SeriesDTO` | Une série. |
| GET | `.../series/{seriesId}/forecast` | — | `Map` | Points de prévision + infos du profil. |
| GET | `.../series/{seriesId}/monthly-behavior` | — | `Map` | Le comportement de la série mois par mois. |

### `AnomalyController` — `/anomalies` (tenant)

| Méthode | Chemin | Paramètres | Renvoie | Rôle |
|---|---|---|---|---|
| GET | `/api/anomalies` | `type`, `severity`, page (tri par score décroissant) | `Page<AnomalyDTO>` | La liste des anomalies. |
| GET | `/api/anomalies/{id}` | — | `AnomalyDTO` | Une anomalie. |
| GET | `/api/anomalies/summary` | — | `Map<String,Long>` | Les compteurs. |
| GET | `/api/anomalies/{id}/distribution` | — | `Map` | La distribution autour d'une anomalie. |
| GET | `/api/anomalies/aggregate` | `type`, `severity` | `Map` | Les compteurs regroupés. |

## Fonctions importantes

| Fonction | Rôle |
|---|---|
| `SeriesService.buildPreview(pipelineId, groupCols)` | Aperçu des séries candidates avant de valider. |
| `SeriesService.confirm(pipelineId, groupCols, deactivated, ignored)` | Construit les profils avec `compute_series.py` et passe les séries à READY. |
| `SeriesService.autoSelectBestGrouping(pipelineId)` | Choisit automatiquement le meilleur regroupement. |
| `SeriesService.updateConfig(seriesId, tolerancePct, toleranceDays, forecastStartToday, active)` | Réglage d'une série. |
| `SeriesForecastService.compute / SeriesMonthlyBehaviorService.compute` | Prévision + comportement mensuel. |
| `AnomalyQueryService.getAnomalies / getById / getSummary / getAggregate / getDistribution` | La lecture des anomalies. |

## Fichiers

```txt
series/
  dto/ (SeriesDTO, AnomalyDTO, SeriesAnalysisDTO, MlSummaryDTO, requêtes build/config, AutoGroupingResultDTO)
  entity/(Series, Anomaly), enums/(SeriesState, AnomalyType, AnomalyStatus, Severity), mapper/, repository/
  service/  SeriesService (+ QueryService, StatsService, LifecycleService, GroupingSupport, MonthlyBehaviorService,
            ForecastService, AnalysisService), DetectionService, AnomalyQueryService, MlSummaryService
  web/SeriesController, AnomalyController
```

Documentation complète : [DOCUMENTATION/09-series](../../../../../../../../../DOCUMENTATION/09-series/).
