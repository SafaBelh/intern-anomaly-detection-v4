# Anomalies Feature

## Role

The anomalies feature lets users inspect statistical or rule-based anomalies produced from documents and series. It is mainly an investigation surface: list suspicious records, open details, inspect distribution context, and send feedback.

## Beginner Mental Model

An anomaly is a warning light. It does not always mean fraud or an error. It means the current document or group is far enough from normal behavior that a human should understand why.

## Main Flow

```mermaid
flowchart TD
  Pipeline[Pipeline detection run] --> Backend[Backend anomalies API]
  Backend --> Api[AnomaliesApi.js]
  Api --> View[AnomaliesView.jsx]
  View --> List[AnomalyList.jsx]
  View --> Detail[AnomalyDetailPanel.jsx]
  Detail --> Distribution[GET /anomalies/id/distribution]
  Detail --> Feedback[POST /feedback/id]
```

## Folder Map

```txt
anomalies/
  api/     HTTP wrappers for anomaly list, aggregate, distribution, feedback
  pages/   Route view, list, detail panel, display utilities
```

## Important Files

| File | Responsibility |
|---|---|
| `api/AnomaliesApi.js` | Calls `/anomalies`, `/anomalies/aggregate`, `/anomalies/{id}/distribution`, and feedback. |
| `pages/AnomaliesView.jsx` | Owns page filters, selected anomaly, and layout. |
| `pages/AnomalyList.jsx` | Displays the paged/listed anomaly results. |
| `pages/AnomalyDetailPanel.jsx` | Shows selected anomaly context, distribution, and decision controls. |
| `pages/anomalyViewUtils.js` | Formatting helpers for labels, scores, and display metadata. |
| `pages/AnomaliesView.css` | Feature-specific styling. |

## Key Concepts

| Concept | Simple Explanation | Technical Meaning |
|---|---|---|
| Score | How unusual the item looks. | Backend-computed anomaly strength. |
| Distribution | What normal values look like. | Series/document sample used for context charts. |
| Aggregate | Summary counts by severity/status/type. | `/anomalies/aggregate` response for KPIs. |
| Feedback | User judgement. | Persisted via `/feedback/{id}` for traceability and tuning. |

## Illustrative Example (Not Hardcoded)

The following values are examples only. They explain anomaly reasoning; do not hardcode these amounts or thresholds.

```txt
Normal supplier invoice: around 9,500 EUR
Current invoice: 38,200 EUR
Tolerance: 20 percent
Result: amount is outside the expected range, so backend emits an anomaly.
```

The detail panel should explain the difference without recomputing the backend algorithm.

## Pitfalls

- Do not treat every anomaly as an alert. Alerts are an operational workflow; anomalies are analytical findings.
- Do not recompute backend scores in React.
- Keep distribution loading isolated to the selected anomaly to avoid heavy list rendering.

## Verification

Run from the frontend project root, meaning the directory that contains the root frontend README:

```powershell
npm run build
npx eslint src
```

Manual check: open anomalies, select an item, verify the detail panel loads distribution data, then send feedback in a safe test environment.
