# connector — mise en place d'un ERP (connexion, SQL d'adaptateur, modèles, profileur)

## Ce que fait ce dossier

Un **connecteur** est la définition réutilisable d'une source ERP : comment l'atteindre et comment la lire. L'admin s'en sert pour : tester la connexion, découvrir le schéma, écrire le **SQL d'adaptateur** qui transforme les tables de l'ERP en documents génériques, laisser le **profileur de séries** proposer le meilleur regroupement, et régler les modèles de pipeline, le modèle de budget et la clé publique / config des widgets. Activer un connecteur pour un tenant crée ses vrais pipelines (voir [tenant](../tenant/TENANT_README.md)). Tout est **réservé à l'`ADMIN`**.

```mermaid
flowchart TD
  A["Admin"] --> W["Assistant connecteur (/admin/connectors)"]
  W --> conn["tester la connexion + découvrir le schéma"]
  W --> sql["SQL d'adaptateur → document générique"]
  W --> prof["profileur de séries → meilleur regroupement"]
  W --> tmpl["modèles de pipeline + budget · config widgets"]
  tmpl --> act["activation du tenant"] --> P["pipelines du tenant"]
```

## Endpoints — `ErpConnectorController` (`/admin/connectors`, `ADMIN`)

Tous sous `/api`.

### CRUD

| Méthode | Chemin | Renvoie | Rôle |
|---|---|---|---|
| POST | `/api/admin/connectors` | `201 ErpConnectorDTO` | Créer un connecteur. |
| GET | `/api/admin/connectors` | `Page<ErpConnectorDTO>` | Lister. |
| GET | `/api/admin/connectors/{id}` | `ErpConnectorDTO` | Un connecteur. |
| PUT | `/api/admin/connectors/{id}` | `ErpConnectorDTO` | Modifier. |
| DELETE | `/api/admin/connectors/{id}` | `204` | Supprimer. |
| POST | `/api/admin/connectors/{id}/duplicate` | `201 ErpConnectorDTO` | Copier un connecteur (avec éventuellement une autre cible JDBC). |
| POST | `/api/admin/connectors/{id}/sync-family` | `Map` | Recopier la config sur les connecteurs de la même famille. |

### Connexion · schéma · aperçu (avec un connecteur pas encore enregistré, ou par id)

| Méthode | Chemin | Rôle |
|---|---|---|
| POST | `/api/admin/connectors/preview-connection` · `/{id}/preview-connection` | Tester la connexion à la source. |
| POST/GET | `/api/admin/connectors/schema` · `/{id}/schema` | Découvrir le schéma de la source. |
| POST | `/api/admin/connectors/preview-table` · `/{id}/preview-table` | Lignes d'exemple d'une table. |
| PUT | `/api/admin/connectors/{id}/schema` | Enregistrer les modifications du schéma. |
| POST | `/api/admin/connectors/{id}/csv-source` (multipart) | Envoyer une table source CSV. |

### SQL d'adaptateur · profileur

| Méthode | Chemin | Rôle |
|---|---|---|
| POST | `/api/admin/connectors/adapter-preview` | Exécuter le SQL d'adaptateur et voir le résultat mappé. |
| POST | `/api/admin/connectors/adapter-distinct` | Valeurs distinctes d'une colonne. |
| POST | `/api/admin/connectors/profile-grouping` | Profileur : noter un regroupement sur une période. |
| POST | `/api/admin/connectors/{id}/validate-pipelines` | Valider les modèles de pipeline activés. |

### Config widgets · modèle de budget

| Méthode | Chemin | Rôle |
|---|---|---|
| GET/PUT | `/api/admin/connectors/{id}/widget-config` | Lire / régler les widgets activés et leur config. |
| GET/PUT | `/api/admin/connectors/{id}/budget-config` | Lire / régler le modèle de budget. |

## Fonctions importantes

| Fonction | Rôle |
|---|---|
| `ErpConnectorService.create / update / duplicate / syncFamily` | Cycle de vie d'un connecteur. |
| `ErpConnectorService.testConnection / discoverSchema / previewTable` | Connexion + découverte du schéma (via `SchemaDiscoveryService`, SQL protégé). |
| `ErpConnectorService.previewAdapterSql / adapterDistinctValues` | L'atelier du SQL d'adaptateur (passe par les adaptateurs du moteur / H2). |
| `SeriesProfilerService.profile(...)` | Note les regroupements possibles pour choisir les meilleures dimensions. |
| `ErpConnectorService.getWidgetConfig / updateWidgetConfig` | Config des widgets du connecteur, lue par l'API widgets. |
| `ErpConnectorService.getBudgetTemplate / updateBudgetTemplate` | Mapping du modèle de budget. |

## Fichiers

```txt
connector/
  dto/ErpConnectorDTO, entity/ErpConnector, enums/(ConnectorStatus, ConnectorType), repository/
  service/  ErpConnectorService, ErpConnectorDtoMapper, ErpConnectorFamilyService, ConnectorCsvSourceService,
            SchemaDiscoveryService, PipelineTemplateService, JoinReconciliationService,
            ExternalTenantValidationService, WidgetConfigService,
            SeriesProfilerService (+ SeriesProfile Calculator/DataFetcher/GroupingCalculator/Math)
  web/ErpConnectorController
```

Le contrat du SQL d'adaptateur est expliqué dans [engine/adapter](../engine/adapter/ADAPTER_README.md). Documentation complète : [DOCUMENTATION/05-connector](../../../../../../../../../DOCUMENTATION/05-connector/).
