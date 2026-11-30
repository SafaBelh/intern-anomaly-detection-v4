# Base de données

## En bref

Une seule base PostgreSQL, **15 tables**, toutes créées par une seule migration Flyway : [`V1__baseline.sql`](../../server/java-backend/src/main/resources/db/migration/V1__baseline.sql). Au démarrage, Hibernate vérifie que les entités correspondent au schéma (`ddl-auto: validate`). Les liens entre tables (`tenant_id`, `pipeline_id`, `series_id`…) sont gérés par le code ; une seule vraie clé étrangère existe : `ai_alerts.anomaly_id → ai_anomalies`.

![Des colonnes de l'ERP au document du moteur](../diagrams/mappingFieldsFromDbToEngineFlow.png)

## Schéma

```mermaid
erDiagram
  ai_tenants ||--o{ ai_tenant_erp_connections : possède
  ai_tenants ||--o{ ai_pipelines : possède
  ai_tenants ||--o{ ai_budget_allocations : possède
  ai_tenants ||--o{ ai_tenant_activation_jobs : possède
  ai_erp_connectors ||--o{ ai_tenant_erp_connections : "relié via"
  ai_erp_connectors ||--o{ ai_pipelines : "modèle de"
  ai_pipelines ||--o{ ai_documents : produit
  ai_pipelines ||--o{ ai_series : construit
  ai_pipelines ||--o{ ai_pipeline_runs : "exécuté en"
  ai_pipeline_runs ||--o{ ai_pipeline_run_logs : journalise
  ai_series ||--o{ ai_documents : regroupe
  ai_series ||--o{ ai_anomalies : "notée en"
  ai_documents ||--o{ ai_anomalies : "signalé en"
  ai_anomalies ||--o| ai_alerts : "devient (FK)"
  ai_alerts ||--o{ ai_feedback : "jugée par"
  ai_tenant_activation_jobs ||--o{ ai_tenant_activation_pipeline_jobs : "un par modèle"
```

```mermaid
flowchart LR
  P["ai_pipelines"] --> D["ai_documents"]
  D --> S["ai_series"]
  D --> AN["ai_anomalies"]
  S --> AN
  AN ==>|FK| AL["ai_alerts"]
  AL --> F["ai_feedback"]
  F -.->|"un rejet élargit la tolérance"| S
```

## Les tables

| Groupe | Table | Contenu |
|---|---|---|
| Configuration | `ai_tenants` | comptes : `username`, `password_hash`, `role`, `active` |
| | `ai_erp_connectors` | définition des ERP, identifiants chiffrés 🔒, config JSON, clé publique |
| | `ai_tenant_erp_connections` | lien tenant ⇄ connecteur ⇄ `external_id` |
| Détection | `ai_pipelines` | flux d'import : `config_json`, statut, curseur |
| | `ai_documents` | factures, commandes… : montant, date, `group_key`, statut, `extra_data` |
| | `ai_series` | profil : `mu`, `sigma`, `cv`, `median_gap_days`, tolérances, état |
| | `ai_anomalies` | écarts : score, gravité, type |
| | `ai_alerts` | alertes à traiter : score, statut, montant attendu |
| | `ai_feedback` | décisions + tolérance avant / après |
| Budget | `ai_budget_allocations` | alloué par axe et par exercice (seul montant stocké) |
| Exploitation | `ai_pipeline_runs` | une exécution : statut, compteurs, erreur Python |
| | `ai_pipeline_run_logs` | détail ligne par ligne d'une exécution |
| | `ai_tenant_activation_jobs` | jobs d'activation |
| | `ai_tenant_activation_pipeline_jobs` | un sous-job par modèle |
| | `ai_audit_logs` | journal d'activité de l'interface |

## Les valeurs possibles

| Colonne | Valeurs |
|---|---|
| `ai_documents.status` | `ACTIVE · NOISE · DUPLICATE · SKIPPED · UNMATCHED · ANOMALY · TREATED · REJECTED` |
| `ai_series.state` | `LEARNING · READY · DORMANT` |
| `ai_anomalies.status` | `PENDING · TREATED` |
| `ai_alerts.status` | `PENDING · CONFIRMED · REJECTED · IGNORED` |
| `severity` | `OK · ALERTE · CRITIQUE` |
| `anomaly_type` | `AMOUNT · RHYTHM_EXTRA · MISSING · VOLUME_SPIKE · BUDGET_MONTHLY_OVERRUN · BUDGET_ANNUAL_OVERRUN` |
| `ai_pipelines.status` | `DRAFT · ACTIVE · PAUSED` |
| `ai_pipeline_runs.status` | `SUCCESS · EMPTY · FAILED` |
| jobs d'activation | `PENDING · RUNNING · PARTIAL_SUCCESS · SUCCESS · FAILED` |

## À noter

- Chaque clé primaire est un `uuid`. `tenant_id` est présent et obligatoire dans presque toutes les tables : c'est lui qui sépare les données des organisations.
- Deux règles d'unicité sur `ai_tenant_erp_connections` : `(tenant_id, connector_id)` et `(connector_id, external_id)`.
- 27 index, surtout sur `tenant_id`, `group_key`, `source_key`, les liens vers le parent et les statuts.
- Pour repartir de zéro : supprimer la base et redémarrer ; Flyway recrée tout.
