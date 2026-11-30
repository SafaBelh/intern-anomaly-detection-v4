# 06 — Pipeline (`pipeline/`)

## En bref

Un **pipeline** est un flux d'import pour un tenant : « lire les factures de cet ERP avec cette configuration, à ce rythme ». Il garde sa configuration, son statut, sa planification et un curseur (jusqu'où il a déjà lu). L'import lui-même est fait par le moteur ([07](../07-engine/)).

## Schéma

```mermaid
stateDiagram-v2
  [*] --> DRAFT: créé
  DRAFT --> ACTIVE: première exécution réussie
  ACTIVE --> PAUSED: pause
  PAUSED --> ACTIVE: reprise
  note right of ACTIVE: seuls les pipelines ACTIVE<br/>sont planifiés
```

```mermaid
flowchart LR
  S["Planificateur<br/>CRON ou POLLING"] --> E["PipelineExecutor<br/>(moteur)"]
  M["Bouton Importer<br/>ou activation"] --> E
  N["Réconciliation de nuit<br/>23h00"] --> E
  E --> R[("ai_pipeline_runs<br/>+ logs")]
```

## Fichiers clés

| Fichier | Rôle |
|---|---|
| [`entity/Pipeline.java`](../../server/java-backend/src/main/java/com/anomaly/detection/pipeline/entity/Pipeline.java) | Le pipeline : `config_json`, `status`, `kind`, curseur |
| [`service/PipelineService.java`](../../server/java-backend/src/main/java/com/anomaly/detection/pipeline/service/PipelineService.java) | Point d'entrée, délègue aux services spécialisés |
| [`service/PipelineSchedulerManager.java`](../../server/java-backend/src/main/java/com/anomaly/detection/pipeline/service/PipelineSchedulerManager.java) | Planification dynamique |
| [`service/PipelineAutomationService.java`](../../server/java-backend/src/main/java/com/anomaly/detection/pipeline/service/PipelineAutomationService.java) | Créer, importer, regrouper et activer en un appel |
| [`service/PipelineDocumentService.java`](../../server/java-backend/src/main/java/com/anomaly/detection/pipeline/service/PipelineDocumentService.java) | Tester ou saisir un document à la main |
| [`service/PipelineDeletionService.java`](../../server/java-backend/src/main/java/com/anomaly/detection/pipeline/service/PipelineDeletionService.java) | Suppression en cascade |

## Comment ça marche

**Configuration** — tout le `PipelineConfigDTO` est stocké en JSON dans `config_json` : SQL, mapping, regroupement, tolérances, statuts, planification.

**Curseur** — `last_cursor_date` + `last_cursor_key` : chaque exécution ne lit que les nouvelles lignes (voir [07](../07-engine/)).

**Statut d'une exécution** — `SUCCESS`, `EMPTY` (rien de nouveau) ou `FAILED`.

**Planification**

| Mode | Fonctionnement |
|---|---|
| `MANUAL` | jamais automatique |
| `CRON` | à heures fixes (ex. tous les jours à 2h) |
| `POLLING` | toutes les N minutes ; après un redémarrage, on reprend le rythme à partir de la dernière exécution |

Au démarrage, tous les pipelines `ACTIVE` sont replanifiés. Chaque tâche remplit le contexte du tenant elle-même et tourne dans une transaction.

**Tester un document à la main** (bouton « Nouvelle facture » de l'Explorateur, widget de score)

| Opération | Rôle |
|---|---|
| `scoreCheckSchema` | Donne la liste des champs à remplir : montant, date, statut, puis chaque dimension |
| `checkDocument` | Calcule le score, n'enregistre rien |
| `confirmDocument` | Calcule le score **et** enregistre (+ anomalie et alerte si besoin) |

- La clé de groupe est toujours **reconstruite par le serveur** à partir des dimensions, comme à l'import ; c'est pour ça que tous les champs sont obligatoires.
- Montant > 0 et date obligatoires.
- Un document saisi à la main suit exactement le même calcul qu'un document importé.

**Suppression** — dans l'ordre : déplanifier → retours → alertes → anomalies → documents → séries → logs → exécutions → pipeline. `resetPipelineData` efface seulement les séries / anomalies / alertes (et éventuellement les documents) pour tout reconstruire.

**Routes** (`/api/pipelines`, accessible aux tenants)

| Groupe | Routes |
|---|---|
| CRUD | `POST /` · `GET /` · `GET /{id}` · `PUT /{id}` · `PUT /{id}/config` · `DELETE /{id}` |
| Automatisation | `POST /automated` · `POST /{id}/import` |
| Aperçu | `POST /{id}/preview` · `/preview/csv` · `/source/preview-connection` |
| Documents | `POST /{id}/documents/check` · `/documents/confirm` |
| Suivi | `GET /{id}/runs` · `GET /{id}/ml-summary` (résumé statistique) |
