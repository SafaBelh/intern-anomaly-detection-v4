# Audit Feature

## Role

The audit feature stores frontend state for audit events. Audit data helps administrators understand who changed configuration, ran workflows, acknowledged alerts, or performed sensitive actions.

## Beginner Mental Model

Audit is the app's black box recorder. It does not decide business logic; it records important actions so administrators can later explain what happened.

## Main Flow

```mermaid
flowchart TD
  UserAction[User or system action] --> Backend[Backend audit log]
  Backend --> Actions[auditActions.js]
  Actions --> Slice[auditSlice.js]
  Slice --> Consumer[Dashboard or future audit screen]
```

## Folder Map

```txt
audit/
  model/   Redux action and slice for audit log state
```

## Important Files

| File | Responsibility |
|---|---|
| `model/auditActions.js` | Async actions for loading audit entries. |
| `model/auditSlice.js` | Stores entries, loading state, and errors. |

## Key Concepts

| Concept | Meaning |
|---|---|
| Audit entry | Immutable record of an important event. |
| Actor | User or system that performed the action. |
| Target | Entity affected by the action, such as connector, tenant, pipeline, alert. |
| Traceability | Ability to explain a change later without relying on memory. |

## Illustrative Example (Not Hardcoded)

The following values are examples only. They show an audit-entry shape; do not hardcode these actors or targets.

```txt
Actor: engine.admin@company.tld
Action: update connector widget config
Target: connector GTI
Time: 2026-07-08 11:42
Reason: enable alerts widget for ERP portal
```

## Pitfalls

- Do not mutate audit entries in frontend state as if they were editable business data.
- Do not put audit API wrappers in unrelated features when a dedicated audit screen is added; keep them here.
- Do not hide audit failures silently in admin-only screens.

## Verification

Run from the frontend project root, meaning the directory that contains the root frontend README:

```powershell
npm run build
npx eslint src
```

Manual check when a screen consumes audit state: trigger a known backend-audited action and verify the newest entry appears with actor, action, target, and timestamp.
