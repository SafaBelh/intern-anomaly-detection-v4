# Budget Feature

## Role

The budget feature explains budget allocation, consumption, forecast, and ERP-tab analysis. It helps users answer: are we consuming the planned budget normally, too fast, or with suspicious anomalies?

## Beginner Mental Model

Imagine each budget line as an envelope of money. ERP documents consume the envelope. The feature compares what was allocated, what has already been consumed, and what the current trend predicts.

## Main Flow

```mermaid
flowchart TD
  Connector[Connector budget mapping] --> Backend[Budget backend]
  Documents[Invoices and orders] --> Backend
  Backend --> Api[BudgetApi.js]
  Api --> View[BudgetView.jsx]
  View --> Analysis[BudgetWidgets + panels]
  View --> ErpTabs[ERP analysis tabs]
  View --> Simulation[SimulationPanel]
```

## Folder Map

```txt
budget/
  api/                 Budget endpoint wrappers
  pages/               Route view and view model
  components/analysis/ High-level widgets and analysis hook
  components/charts/   Recharts visualizations
  components/erpAnalysis/ ERP-style tabs and aggregations
  components/panels/   Table, drawer, connector bar, simulation panels
  utils/               Budget formatting and helper functions
```

## Important Files

| File | Responsibility |
|---|---|
| `api/BudgetApi.js` | Calls `/budget/connectors`, `/budget/series-analysis`, and `/budget/analysis`. |
| `pages/BudgetView.jsx` | Route-level screen and layout. |
| `pages/useBudgetViewModel.js` | Loads data, manages selected connector/tab/state. |
| `pages/BudgetViewModel.js` | Feature view-model helpers and derived display state. |
| `components/analysis/useBudgetAnalysis.js` | Client-side preparation of backend budget payloads for widgets. |
| `components/analysis/BudgetWidgets.jsx` | KPI cards and high-level status indicators. |
| `components/erpAnalysis/ErpAnalysisTabs.jsx` | Tab controller for ERP-style analysis. |
| `components/erpAnalysis/erpKindAggregation.js` | Aggregates ERP rows by kind/dimension for display. |
| `components/panels/GlobalBudgetTable.jsx` | Main budget table. |
| `components/panels/PointerDrawer.jsx` | Detail drawer for one budget pointer/key. |
| `components/panels/SimulationPanel.jsx` | What-if simulation UI. |
| `utils/budgetHelpers.js` | Formatting and small reusable budget helpers. |

## Key Concepts

| Concept | Simple Explanation |
|---|---|
| Allocation | Money planned for a budget line. |
| Consumption | Money already spent or committed. |
| Pointer | Stable budget key such as `centre=30|article=300`. |
| Axis | One part of the pointer, such as `centre` or `article`. |
| Forecast | Estimated future consumption based on current trend/series. |
| Gap | Difference between consumption and allocation. |

## Core Formula Style

The backend owns authoritative calculations. The UI may format or aggregate returned rows for charts, but it should not become the source of truth.

```txt
consumption = liquidated invoices + committed orders
gap = consumption - allocated budget
remaining = allocated budget - consumption
```

## Illustrative Example (Not Hardcoded)

The following values are examples only. They explain the calculation model; do not hardcode these budget keys, amounts, or column names.

```txt
Budget pointer: centre=30|article=300
Allocated budget: 152,000 EUR
Liquidated invoices: 123,713 EUR
Committed orders: 20,000 EUR

Consumption = 123,713 + 20,000 = 143,713 EUR
Remaining = 152,000 - 143,713 = 8,287 EUR
Gap percent = -8,287 / 152,000 * 100 = -5.45 percent
```

The budget line is below allocation, but if the forecast predicts another 30,000 EUR before year end, the UI can mark it as a future overrun risk.

## Budget Axis Mapping

ERP columns differ by system. The connector maps them into stable axes.

```txt
Invoice row: SERCBU=30, SERART=300
Budget row:  PTRCLE1=30, PTRCLE2=300

Connector mapping:
  SERCBU  -> centre
  SERART  -> article
  PTRCLE1 -> centre
  PTRCLE2 -> article

Stable key:
  centre=30|article=300
```

## Pitfalls

- Do not hardcode ERP column names in budget components.
- Do not mix allocation and consumption sources without connector mapping.
- Do not silently change formulas in the UI. Update backend, tests, and `docs/BUDGET_TABS_CALCULATIONS.md` first.
- Keep `BudgetApi.js` as the only HTTP boundary for budget screens.

## Verification

Run from the frontend project root, meaning the directory that contains the root frontend README:

```powershell
npm run build
npx eslint src
```

Manual check: select a connector with budget mapping, open Synthese/Previsions/detail drawer, and verify allocation, consumption, remaining, and forecast signs are consistent.

## Related Documentation

- `../../../../docs/BUDGET_TABS_CALCULATIONS.md`
- `../../../../docs/CONTRACT_ADAPTER_ARCHITECTURE.md`
