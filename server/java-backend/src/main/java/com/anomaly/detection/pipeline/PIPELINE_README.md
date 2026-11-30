# pipeline — le flux d'import d'un tenant

## Ce que fait ce dossier

Un **pipeline** est le flux d'import configuré d'un tenant : une source (JDBC / CSV / API), le mapping des champs, le regroupement, les listes de statuts, les contrôles actifs, le type de document, la fenêtre de dates, une planification et un curseur incrémental. Ce dossier gère le cycle de vie du pipeline (créer, configurer, importer, supprimer), l'historique des exécutions et leur journal ligne par ligne, la vérification / saisie manuelle d'un document, et les tâches planifiées. L'exécution elle-même est faite par [engine/executor](../engine/executor/EXECUTOR_README.md).

```mermaid
flowchart TD
  cfg["configurer (mapping, regroupement, contrôles, dates, planification)"] --> create["POST /pipelines · /automated"]
  create --> imp["POST /{id}/import"]
  imp --> ex["PipelineExecutor"] --> res["PipelineRun + journal"]
  res --> report["GET /{id}/runs · /runs/{runId}/logs"]
```

## Endpoints

Tous sous `/api`. `/pipelines` est limité au tenant ; `/admin/pipelines` demande `ADMIN`.

### `PipelineController` — `/pipelines` (tenant)

| Méthode | Chemin | Renvoie | Rôle |
|---|---|---|---|
| GET | `/api/pipelines` | `Page<PipelineDTO>` | Les pipelines du tenant. |
| GET | `/api/pipelines/{id}` | `PipelineDTO` | Un pipeline. |
| POST | `/api/pipelines` | `201 PipelineDTO` | Créer un pipeline. |
| POST | `/api/pipelines/automated` | `202 PipelineDTO` | Créer et activer automatiquement. |
| PUT | `/api/pipelines/{id}` | `PipelineDTO` | Modifier. |
| PUT | `/api/pipelines/{id}/settings` | `PipelineDTO` | Modifier seulement les réglages. |
| DELETE | `/api/pipelines/{id}` | `204` | Supprimer. |
| POST | `/api/pipelines/source/preview-connection` · `/source/schema` | `Map` | Tester une source / découvrir son schéma. |
| POST | `/api/pipelines/{id}/preview/csv` · `/preview/csv-table` (multipart) | `Map` | Aperçu d'un CSV envoyé (simple / table nommée). |
| POST | `/api/pipelines/{id}/preview` | `Map` | Aperçu d'une source JDBC / API à partir d'une config. |
| POST | `/api/pipelines/{id}/import` | `PipelineRunDTO` | Lancer l'import initial. |
| GET | `/api/pipelines/{id}/runs` | `Page<PipelineRunDTO>` | Historique des exécutions. |
| POST | `/api/pipelines/{id}/documents/check` | `DetectResponse` | Noter un document saisi à la main (sans l'enregistrer). |
| POST | `/api/pipelines/{id}/documents/confirm` | `201 DocumentDTO` | Enregistrer un document saisi à la main dans sa série. |
| GET | `/api/pipelines/{id}/ml-summary` | `MlSummaryDTO` | Résumé statistique du pipeline et de ses séries. |

### `PipelineRunLogController` — `/pipelines/{pipelineId}/runs/{runId}/logs` (tenant)

| Méthode | Chemin | Renvoie | Rôle |
|---|---|---|---|
| GET | `.../logs` | `Page<PipelineRunLogDTO>` | Journal ligne par ligne (filtre `category` : IMPORTED / SKIPPED / …). |
| GET | `.../logs/summary` | `Map` | Nombre par catégorie + total importé. |

### `AdminPipelineController` — `/admin/pipelines` (`ADMIN`)

| Méthode | Chemin | Renvoie | Rôle |
|---|---|---|---|
| GET | `/api/admin/pipelines` | `Page<PipelineDTO>` | Tous les pipelines. |
| GET | `/api/admin/pipelines/{id}` | `PipelineDTO` | Un pipeline. |
| GET | `/api/admin/pipelines/tenant/{tenantId}` | `Page<PipelineDTO>` | Les pipelines d'un tenant. |
| GET | `/api/admin/pipelines/runs/{runId}/logs` | `Page<PipelineRunLogDTO>` | Journal d'une exécution (admin). |

## Fonctions importantes

| Fonction | Rôle |
|---|---|
| `PipelineService.triggerInitialImport(id)` | Lance l'import initial (via `PipelineAutomationService` → `PipelineExecutor`). |
| `PipelineService.checkDocument(id, dto)` / `confirmDocument(id, dto)` | Saisie manuelle : noter, puis enregistrer dans la série. |
| `PipelineService.createAutomatedPipeline(request)` | Créer et activer en une fois. |
| `PipelineSchedulerManager` | Planification CRON / POLLING des pipelines `ACTIVE`. |
| `CleanupScheduler` / `NightlyReconcileScheduler` | Nettoyage ; réconciliation des provisoires chaque nuit (23h). |

## Fichiers

```txt
pipeline/
  dto/ (+ dto/config/ PipelineConfigDTO, FieldMappingDTO, JoinConfigDTO, TableConfigDTO, ScheduleConfigDTO, …)
  entity/(Pipeline, PipelineRun, PipelineRunLog), enums/, mapper/, repository/
  service/  PipelineService (façade) + CrudService, ConfigService, RunService, DeletionService,
            DocumentService, PreviewService, DtoAssembler, AutomationService, SchedulerManager,
            CleanupScheduler, NightlyReconcileScheduler
  web/PipelineController, AdminPipelineController, PipelineRunLogController
```

Documentation complète : [DOCUMENTATION/06-pipeline](../../../../../../../../../DOCUMENTATION/06-pipeline/).
