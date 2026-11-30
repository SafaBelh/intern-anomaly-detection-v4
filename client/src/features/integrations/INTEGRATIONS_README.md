# Integrations Feature

## Role

The integrations feature is the connector administration workspace. It lets an engine admin define an ERP connector, test its connection, explore schema, write adapter SQL, configure pipeline templates, map budget axes, link tenants, and deploy tenant activations.

## Beginner Mental Model

An ERP connector is a translator. The ERP speaks in its own tables and columns. AnomalyIQ needs a generic contract. This feature builds the translation rules, then sends them to the backend.

## Main Connector Flow

```mermaid
flowchart TD
  Catalog[Connector catalog] --> Wizard[ConnectorWizardModal]
  Wizard --> Identity[Identity step]
  Wizard --> Connection[Connection step]
  Connection --> Exploration[Schema exploration]
  Exploration --> Adapter[Adapter SQL workbench]
  Adapter --> Pipelines[Pipelines step]
  Pipelines --> Budget[Budget step]
  Budget --> Tenants[Tenant linking]
  Tenants --> Deploy[Activation/deploy]
  Deploy --> Backend[Java backend creates tenant pipelines]
```

## Adapter SQL Flow

```mermaid
sequenceDiagram
  participant Admin
  participant UI as AdapterSqlWorkbench
  participant API as IntegrationAdminApi
  participant Backend as /admin/connectors/adapter-preview
  Admin->>UI: paste SELECT
  UI->>API: previewAdapterSql(payload)
  API->>Backend: POST adapter-preview
  Backend-->>API: columns + sample rows
  API-->>UI: preview result
  UI->>Admin: map roles and dimensions
```

## Folder Map

```txt
integrations/
  api/                  Admin connector endpoint wrappers
  components/adapter/   Adapter SQL editor, preview, dimensions/status blocks
  components/assistant/ Integration assistant UI
  components/budget/    Budget mapping step
  components/catalog/   Connector cards, family cascade, duplicate/delete dialogs
  components/pipelines/ Pipeline template configuration step
  components/profiler/  Series grouping profiler visualizations
  components/report/    ERP report modal
  components/schema/    Schema ERD and force graph
  components/tenants/   Tenant linking, import, activation, bulk deploy
  components/wizard/    Wizard shell and individual wizard steps
  model/                Connector wizard models and validation helpers
  pages/                Integrations route
  utils/                Import, normalization, validation, theme, wizard helpers
```

## Important Files

| File | Responsibility |
|---|---|
| `pages/IntegrationsView.jsx` | Route-level orchestration for connector catalog and wizard. |
| `api/IntegrationAdminApi.js` | Calls admin connector endpoints, adapter preview, grouping profiler, activation status. |
| `api/connectorApi.js` | Converts wizard state to/from backend connector payloads. |
| `components/wizard/ConnectorWizardModal.jsx` | Wizard shell for creating/editing connectors. |
| `components/wizard/WizardSteps.jsx` | Coordinates step rendering. |
| `components/adapter/AdapterSqlWorkbench.jsx` | Adapter SQL editor/preview workspace. |
| `components/pipelines/PipelinesStep.jsx` | Pipeline template and field mapping configuration. |
| `components/budget/BudgetStep.jsx` | Budget template and axis mapping configuration. |
| `components/tenants/TenantsStep.jsx` | Tenant linking, import, activation, and bulk deploy workflow. |
| `model/PipelineValidation.js` | Validation rules for pipeline templates. |
| `model/adapterWorkbenchModel.js` | State helpers for adapter workbench. |
| `utils/connectorImport*.js` | Connector JSON import, parsing, normalization, validation, processing. |

## Key Concepts

| Concept | Meaning |
|---|---|
| Connector | ERP definition: connection, schema, templates, budget rules, auth, widget config. |
| Adapter SQL | Read-only SELECT that outputs the generic contract from ERP tables. |
| Pipeline template | Reusable pipeline definition stored on a connector and instantiated for tenants. |
| Table role | Meaning assigned to a source table, such as invoice, order, budget. |
| Field mapping | Mapping from ERP columns to normalized fields like amount, date, supplier. |
| Tenant linking | Matching platform tenants to ERP databases/tenant identifiers. |
| Activation | Backend job that creates tenant-scoped runtime pipelines from connector config. |

## Illustrative Adapter SQL Example (Not Hardcoded)

The following SQL is an example only. It explains the expected SELECT shape; do not hardcode these table or column names.

```sql
SELECT
  f.FACNUM AS source_key,
  f.SERFOU AS supplier,
  f.SERMNT AS amount,
  f.SERDAT AS document_date,
  f.SERCBU AS centre,
  f.SERART AS article
FROM FACTURES f
WHERE f.SERDAT >= :startDate
```

The wizard previews the columns, then the admin maps each column to a normalized role. The backend stores the connector contract and later uses it to import documents.

## Illustrative Budget Mapping Example (Not Hardcoded)

The following values are examples only. They explain axis mapping; do not hardcode these ERP columns.

```txt
Consumption table columns:
  SERCBU -> centre
  SERART -> article

Budget table columns:
  PTRCLE1 -> centre
  PTRCLE2 -> article

Stable budget key:
  centre=30|article=300
```

## Illustrative Tenant Activation Example (Not Hardcoded)

The following values are examples only. They explain activation metadata; do not hardcode connector names or tenant ids.

```txt
Connector: GroundTruth INAMI
Platform tenant: Clinique Nord
ERP external id: CLINIQUE_NORD
Activation result: backend creates tenant pipelines and stores runtime source connection.
```

## Pitfalls

- Do not drop fields from `connectorApi.js` transforms; reopening a connector depends on hydration logic.
- Do not let the UI send the wizard's matching metadata as backend `tenantDefaults` unless it matches the backend DTO shape.
- Do not bypass backend adapter preview. SQL validation and bounding belong to backend endpoints.
- Do not put widget JWT private keys in browser-side connector config.

## Verification

Run from the frontend project root, meaning the directory that contains the root frontend README:

```powershell
npm run build
npx eslint src
```

Manual check: create or edit a test connector, preview connection, preview adapter SQL, reopen the wizard, verify mappings survived, then run a tenant activation in a safe test environment.

## Related Documentation

- `../../../../docs/CONTRACT_ADAPTER_ARCHITECTURE.md`
- `../../../../docs/ASKGO_GROUND_TRUTH.md`
- `../../../../docs/GROUND_TRUTH.md`
