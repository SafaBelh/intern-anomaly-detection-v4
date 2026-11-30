# Documents Feature

## Role

The documents feature owns the frontend cache and API wrapper for generic ERP documents. Other screens use documents to display invoices, orders, distributions, and explorer data.

## Beginner Mental Model

A document is a normalized ERP row. It could come from an invoice table, order table, or another source, but the backend converts it into a common shape so the UI can work the same way for different ERPs.

## Main Flow

```mermaid
flowchart TD
  ERP[ERP source rows] --> Backend[Backend normalization]
  Backend --> API[GET /documents]
  API --> DocumentsApi[documentsApi.js]
  DocumentsApi --> Actions[documentsSlice.js]
  Actions --> Consumers[Explorer, dashboard, pipeline workspace]
```

## Folder Map

```txt
documents/
  api/     HTTP wrapper for generic documents
  model/   Redux slice and selectors for document cache
```

## Important Files

| File | Responsibility |
|---|---|
| `api/documentsApi.js` | Calls `GET /documents` with filters/paging. |
| `model/documentsSlice.js` | Stores document list/cache, loading state, and errors. |
| `model/documentSelectors.js` | Central selectors for consumers. |

## Generic Document Shape

The exact backend DTO can evolve, but most UI consumers expect these ideas:

| Field Type | Purpose |
|---|---|
| Identifier | Stable document id and/or source key. |
| Type | Invoice, order, credit note, or another configured record type. |
| Amount | Monetary value used by budget and anomaly flows. |
| Date | Accounting, invoice, order, or event date. |
| Status | Business status normalized by connector mapping. |
| Group key | Series grouping key, often supplier or budget pointer. |
| Extra fields | ERP-specific values retained for display and investigation. |

## Illustrative Example (Not Hardcoded)

The following values are examples only. They show normalization shape; do not hardcode these ERP column names.

```txt
ERP row:
  FACNUM=F-2026-0031
  SERFOU=SUP-778
  SERMNT=42000
  SERDAT=2026-02-10

Generic document:
  sourceKey=F-2026-0031
  supplier=SUP-778
  amount=42000
  documentDate=2026-02-10
  recordType=INVOICE
```

## Pitfalls

- Do not add ERP-specific document fields to shared UI assumptions unless they are normalized first.
- Do not create a second documents cache inside Explorer.
- Do not ignore tenant scope. Documents are always tenant-sensitive.

## Verification

Run from the frontend project root, meaning the directory that contains the root frontend README:

```powershell
npm run build
npx eslint src
```

Manual check: open Explorer or a dashboard section that loads documents, filter by tenant, and confirm returned rows match the selected tenant context.
