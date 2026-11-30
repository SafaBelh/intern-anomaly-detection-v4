# Explorer Feature

## Role

The explorer feature lets users search and inspect normalized documents. It also supports manual document entry and OCR-assisted extraction for cases where a record must be reviewed or created outside the normal connector pipeline.

## Beginner Mental Model

Explorer is a spreadsheet-like investigation screen for backend-normalized documents. It is not the place where connector rules are defined; it is the place where users inspect what the connector and pipeline produced.

## Main Flow

```mermaid
flowchart TD
  User[User opens Explorer] --> View[ExplorerView.jsx]
  View --> Toolbar[ExplorerToolbar.jsx]
  View --> Documents[documents feature/API]
  Documents --> Table[ExplorerDocumentTable.jsx]
  User --> Manual[ManualDocumentModal.jsx]
  Manual --> OCR[ocrExtraction.js]
```

## Folder Map

```txt
explorer/
  components/   Manual document modal and OCR extraction helpers
  model/        Explorer constants
  pages/        Route view, toolbar, table, row utilities
```

## Important Files

| File | Responsibility |
|---|---|
| `pages/ExplorerView.jsx` | Route-level screen and local filter/table state. |
| `pages/ExplorerToolbar.jsx` | Search, filter, and action controls. |
| `pages/ExplorerDocumentTable.jsx` | Document table rendering. |
| `pages/explorerRecordUtils.js` | Converts records into display-safe values. |
| `components/ManualDocumentModal.jsx` | Modal for manually entering or reviewing a document. |
| `components/ocrExtraction.js` | OCR helper logic for extracting fields from text. |
| `model/ExplorerConstants.js` | Constants used by Explorer screens. |

## Key Concepts

| Concept | Meaning |
|---|---|
| Normalized document | Backend document shaped from ERP-specific rows. |
| Manual document | User-entered record for exceptional or test workflows. |
| OCR extraction | Helper that proposes values from a scanned/text document. |
| Display row | UI-safe row created from backend fields and extra fields. |

## Illustrative Example (Not Hardcoded)

The following values are examples only. They explain a user flow; do not hardcode supplier or document ids.

```txt
User searches supplier SUP-778.
Explorer loads documents for the current tenant.
User opens invoice F-2026-0031.
The table shows normalized amount/date/status plus ERP-specific extra fields.
```

## Pitfalls

- Do not duplicate document fetching logic already owned by `features/documents`.
- Do not assume every document has the same ERP-specific extra fields.
- OCR output is a helper proposal, not trusted source data.

## Verification

Run from the frontend project root, meaning the directory that contains the root frontend README:

```powershell
npm run build
npx eslint src
```

Manual check: open Explorer, apply search/filter, inspect a row with extra fields, and open the manual document modal.
