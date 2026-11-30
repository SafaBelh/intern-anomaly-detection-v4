# Pipelines Feature

## Role

The pipelines feature manages runtime pipelines: create, edit settings, run/import documents, configure mappings, build series, inspect ML summaries, and review run reports.

## Beginner Mental Model

A pipeline is a conveyor belt. It takes source data from a connector or upload, cleans it, maps it to generic documents, builds series, detects anomalies, and exposes results to dashboards.

## Main Pipeline Flow

```mermaid
flowchart TD
  Config[Pipeline configuration] --> Source[Source preview/import]
  Source --> Documents[Generic documents]
  Documents --> Cleaning[Cleaning step]
  Cleaning --> Mapping[Mapping step]
  Mapping --> Series[Build/confirm series]
  Series --> Detection[Detection and ML summary]
  Detection --> Alerts[Alerts and run report]
```

## Existing Pipeline Edit Flow

Existing pipeline editing is intentionally narrow.

```mermaid
flowchart TD
  User[Open config modal] --> General[General tab]
  User --> Tolerances[Tolerances tab]
  General --> Save[PUT /pipelines/id/settings]
  Tolerances --> Save
  Save --> Backend[Partial settings update]
  Backend --> Keep[Keep source, SQL, mapping, statuses, budget axes]
```

## Folder Map

```txt
pipelines/
  api/                         Pipeline and workspace endpoint wrappers
  components/card/             Pipeline cards for list screen
  components/config/           Create/edit config modal and save controller
  components/ml/               ML summary visualizations
  components/runReport/        Pipeline run report drawer
  components/steps/            General, schedule, source, algorithm/tolerance sections
  model/                       Redux slice, selectors, actions
  pages/                       Pipeline list and workspace
  pages/PipelineWorkspaceView/ Multi-step operational workspace
```

## Important Files

| File | Responsibility |
|---|---|
| `api/pipelinesApi.js` | CRUD/settings/mapping/source/run/series endpoints. |
| `api/PipelineWorkspaceApi.js` | Workspace API helpers for documents, series, forecast, ML, detection flows. |
| `pages/PipelinesView.jsx` | Pipeline list route, create/edit/run entry points. |
| `components/card/PipelineCard.jsx` | Pipeline summary card. |
| `components/config/PipelineConfigForm.jsx` | Existing pipeline config modal. |
| `components/config/PipelineConfigCreateView.jsx` | Create flow with source/adapter setup. |
| `components/config/PipelineConfigFormController.jsx` | Modal state orchestration. |
| `components/config/usePipelineConfigSave.js` | Chooses full save vs settings-only save. |
| `components/steps/PipelineGeneralSettingsStep.jsx` | Name/description/schedule settings. |
| `components/steps/PipelineAlgorithmSettingsStep.jsx` | Tolerance and algorithm settings. |
| `components/runReport/PipelineRunReportDrawer.jsx` | Run history/report details. |
| `pages/PipelineWorkspaceView/index.jsx` | Workspace route entry. |
| `pages/PipelineWorkspaceView/PipelineWorkspaceStepRenderer.jsx` | Chooses current workspace step. |
| `pages/PipelineWorkspaceView/SeriesConfigStep.jsx` | Series configuration workflow. |
| `components/ml/MLContent.jsx` | ML analytics container. |
| `model/pipelinesSlice.js` | Pipeline list/cache state. |

## Key Concepts

| Concept | Meaning |
|---|---|
| Create flow | Full pipeline setup, including source and mapping. |
| Existing settings edit | Narrow update for name, description, schedule, tolerances only. |
| Mapping | Connects source fields to normalized document fields. |
| Series | Baseline groups used for rhythm/amount anomaly detection. |
| Tolerance percent | Allowed amount deviation. |
| Tolerance days | Allowed timing deviation. |
| `kFactor` | Multiplier that widens or tightens statistical detection threshold. |

## Illustrative Detection Formula Example (Not Hardcoded)

The following formula and values are examples only. They explain detection concepts; backend services own the real formulas.

The backend owns final anomaly calculations, but UI labels should explain the idea.

```txt
expected amount = historical average for series
allowed amount delta = expected amount * tolerancePct / 100
z-like threshold = dispersion * kFactor
```

Illustrative values only:

```txt
Expected invoice: 10,000 EUR
Tolerance: 15 percent
Allowed range from tolerance: 8,500 to 11,500 EUR
Current invoice: 14,000 EUR
Result: outside tolerance, so backend can flag it depending on series rules.
```

## Settings-Only Save Contract

For an existing pipeline, the UI must save only:

```txt
name
schedule
kFactor
```

It must not overwrite adapter SQL, source connection, roles, mappings, statuses, grouping, or budget axes. Those belong to creation/connector configuration or dedicated backend flows.

## Pitfalls

- Do not reintroduce source/adapter exploration into existing pipeline edit unless backend contract changes.
- Do not use `PUT /pipelines/{id}` for narrow settings edits; use `PUT /pipelines/{id}/settings`.
- Do not let workspace demo/local data become authoritative. Backend responses are the source of truth.
- Keep tenant impersonation params when engine admin opens a tenant pipeline.

## Verification

Run from the frontend project root, meaning the directory that contains the root frontend README:

```powershell
npm run build
npx eslint src
npx knip
```

Manual check: edit an existing pipeline setting, save, reopen, and confirm source SQL/mapping/status/budget axes did not change. Then open workspace series config and verify tenant-scoped data loads.
