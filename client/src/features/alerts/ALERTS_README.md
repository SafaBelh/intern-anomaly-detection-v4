# Alerts Feature

## Role

The alerts feature is the operational inbox for risk signals. A pipeline or anomaly process produces an alert, the user reviews it, changes its status, and can send feedback so the backend keeps the decision trace.

## Beginner Mental Model

Think of alerts as the app's task list. An anomaly says "this looks unusual"; an alert says "someone must look at this and decide what to do".

## Main Flow

```mermaid
flowchart TD
  Backend[Backend alert service] --> Api[alertsApi.js]
  Api --> Actions[alertActions.js]
  Actions --> Slice[alertsSlice.js]
  Slice --> View[AlertsView.jsx]
  View --> Card[AlertCard.jsx]
  Card --> Status[PATCH /alerts/id/status]
  Card --> Feedback[POST /feedback/id]
```

## Folder Map

```txt
alerts/
  api/          HTTP calls for alert list, status updates, feedback
  components/   Alert cards and display helpers
  model/        Redux slice, selectors, async actions
  pages/        Route-level alert center screen
```

## Important Files

| File | Responsibility |
|---|---|
| `api/alertsApi.js` | Calls `/alerts`, `/alerts/{id}/status`, and `/feedback/{id}`. |
| `model/alertActions.js` | Async Redux actions for loading and mutating alerts. |
| `model/alertsSlice.js` | Stores alert cache, loading state, and local updates. |
| `model/alertSelectors.js` | Central selectors for components that read alerts. |
| `pages/AlertsView.jsx` | Page-level layout, filters, and alert list orchestration. |
| `components/AlertCard.jsx` | One alert row/card with status and feedback actions. |
| `components/alertViewUtils.js` | Formatting, severity helpers, and UI labels. |

## Key Concepts

| Concept | Meaning |
|---|---|
| Alert | A user-facing signal requiring review. |
| Status | Backend-owned workflow state such as pending, acknowledged, or resolved. |
| Feedback | User decision/comment sent to `/feedback/{id}`. |
| Tenant scope | Engine admins may pass `adminTenantId`; `apiClient` converts it to `X-Tenant-ID`. |

## Illustrative Example (Not Hardcoded)

The following values are examples only. They explain the alert lifecycle; do not hardcode these amounts or labels.

```txt
Invoice amount: 42,000 EUR
Expected range for series: 8,000-12,000 EUR
Backend creates anomaly: amount too high
Backend creates alert: user must review the suspicious invoice
User marks alert as resolved with comment: "Valid annual renewal"
```

## Pitfalls

- Do not invent alert statuses in the UI. Status values must match backend support.
- Do not bypass `sendAlertFeedback`; feedback is part of the audit trail.
- Do not calculate anomaly severity here. The backend owns risk scoring.

## Verification

Run from the frontend project root, meaning the directory that contains the root frontend README:

```powershell
npm run build
npx eslint src
```

Manual check: open the alert center, filter by tenant if admin, change one alert status in a test database, and confirm the card updates without losing the list.
