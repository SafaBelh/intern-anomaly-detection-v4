# AskGo — 3 real clients, one multi-tenant ERP DB

A realistic multi-tenant test bed built from **three real client datasets** — **INAMI**,
**Ordi** (Ordiges), and **KCE** — loaded into a **single** PostgreSQL database (`askgo`)
and separated by a `tenant_id` column. All three export the same CIVITAS/Anael
(INAMI) shape, so they share one set of tables; `tenant_id` is what keeps each
client's data from leaking into the others.

One connector (`askgo_connector.json`) imports the whole thing via the assistant
and onboards the three tenants **inami / ordi / kce**.

---

## 1. Files

| File | Purpose |
|---|---|
| `build_askgo.py` | Reads the 3 source folders and writes both `data/askgo_*.csv` and the self-contained `askgo_pgadmin.sql` (unified schema, `tenant_id` prepended). Re-runnable. |
| `askgo_pgadmin.sql` | Creates the same 6 tables and loads all data with batched `INSERT`s; no psql or external CSVs required. |
| `askgo_schema.sql` | Creates the 6 unified tables + indexes and `\copy`s the CSVs. |
| `load_askgo.ps1` | One command: build CSVs → create DB `askgo` → load → print a per-tenant leak check. |
| `askgo_connector.json` | Assistant import: JDBC to `askgo`, facture + commande pipelines, budget by axes, 3 tenants. |
| `data/askgo_*.csv` | The generated unified CSVs (git-ignored if large). |

Source folders (siblings of this one): `../InamiData`, `../OrdiData`, `../KceData`.

### Run
```powershell
./load_askgo.ps1                 # build + create DB + load + sanity check
# App: import askgo_connector.json → Exécuter each pipeline (roles pre-filled) → Save
#      → link platform tenants for external ids inami / ordi / kce → Deploy
```

### Run with pgAdmin only

First regenerate `askgo_pgadmin.sql` with `python build_askgo.py` whenever the source
exports change. In pgAdmin, create an empty database named `askgo`, connect to it,
open **Query Tool**, open `askgo_pgadmin.sql`, and select **Run**. The file contains
the table DDL, all tenant data as batched multi-row `INSERT`s, indexes, and `ANALYZE`
inside one transaction. It does not contain `CREATE DATABASE`, psql `\copy`, or any
dependency on the generated CSV files.

---

## 2. The three clients

| Tenant | Source folder | Invoice hdr | Invoice lines | Suppliers | Budget rows | Orders | Date span |
|---|---|--:|--:|--:|--:|--:|---|
| **inami** | `InamiData` | 43 011 | 70 724 | 33 729 | 78 896 | 16 617 | 1992 → 2025 |
| **ordi** | `OrdiData` | 12 244 | 33 940 | 2 025 | 8 325 | 0 | 2006 → 2026 |
| **kce** | `KceData` | 18 273 | 20 574 | 5 524 | 5 296 | 0 | 2013 → 2026 |

Only **INAMI** ships orders (`epctet`/`epcdet`); Ordi and KCE have none, so the
commande pipeline naturally yields rows for INAMI only. (KCE's `cptmvt`/`blpmnt` and
Ordi's extra exports are not part of the facture/budget contract and are not loaded.)

The data is **old** — set an import start date on the pipelines to bound the window
(this is one of the real reasons the import start-date feature exists).

---

## 3. Unified schema (all columns `text`; every row carries `tenant_id`)

```
 FACTURES                          ORDERS (INAMI only)          SUPPLIERS
 epftet (header)                   epctet (header)              tiers
   tenant_id                         tenant_id                    tenant_id
   serepftet  id                     serepctet  id                sercpttie  acct
   sercpttie  supplier acct          epcdat     date              tienom1    name
   facdat     date          ┐        epcintsta  status            sertie / tiecod
   epfintsta  status        │            │ 1→n
   locnetmnt  header total  │            ▼                       BUDGET
       │ 1→n                │        epcdet (line)                budget
       ▼                    │          tenant_id                   tenant_id
 epfdet (line = the doc)    │          serepcdet  id               ptrcle1  == sercbu
   tenant_id                │          serepctet  FK               ptrcle2  == serart
   serepfdet  id (KEY)      │          sercbu/serart/sernat        budexe / pernum / mnttyp
   serepftet  FK ───────────┘          locbrumnt  amount           mnt01..mnt20
   sercbu     centre  ← pointer
   serart     article ← pointer
   sernat     nature
   locbruliq  line amount ← monitored €
   budexe     year
```

The monitored document = **one invoice LINE** (`epfdet`); supplier + date come from
the header, amount + budget pointer from the line. Grain = `epfdet ⋈ epftet`.

---

## 4. No cross-tenant leak — why the joins are tenant-scoped

Document, header, supplier and budget ids are **only unique within a client**, not
across all three. Measured on the loaded DB:

> **9 450 invoice-header ids (`serepftet`) exist in more than one tenant.**

So a plain `epfdet ⋈ epftet ON serepftet` would attach an INAMI line to an Ordi/KCE
header — a real leak. Every join in the connector adapter SQL therefore carries the
tenant predicate:

```
join epftet h on h.serepftet = l.serepftet AND h.tenant_id = l.tenant_id
left join tiers t on t.sercpttie = h.sercpttie AND t.tenant_id = h.tenant_id
```

With the scope, the facture SELECT returns **exactly** the per-tenant line counts
(70 724 + 20 574 + 33 940 = 125 238 = every line, no fan-out, no loss). The engine
then splits rows per tenant on the `tenant_id` role
(`tenantMatching.externalTenantIdColumn = tenant_id`, `externalTenantFilter` blank).

---

## 5. Statuses & budget

- **Status** (`EPFINTSTA` / `EPCINTSTA`): `40` & `50` = FINAL, `90` = REJECTED
  (never imported), else PROVISIONAL. The data is almost entirely `40` (final) with a
  small tail of `90`.
- **Budget** is `pernum = 12` (year-end ceiling). The allocation **column differs per
  client** — a genuine data-quality fact, not an engine issue:

| Tenant | Allocation column(s) | Σ alloc @ pernum=12 | Note |
|---|---|--:|---|
| inami | MNT02+MNT04+MNT05+MNT06 | ~221 B€ | **inflated** — the known INAMI budget data-quality problem (see `../GroundTruthInami`), not a bug |
| kce | MNT02+MNT04+MNT05+MNT06 | ~5.0 M€ | clean |
| ordi | **MNT12/MNT14/MNT15** | ~9.8 M€ | Ordi posts to different columns; MNT02–06 are empty |

The connector's budget SQL uses the INAMI/KCE sum and **falls back to `MNT14`** when
that sum is 0 (Ordi), so all three get a non-zero allocation out of the box. Verify /
retune the allocation column per tenant in the budget step — the correct column is a
per-client decision, so this fallback is a starting point, not ground truth.

All three map the pointer by axis **name**: budget columns are `PTRCLE1/PTRCLE2`,
invoice lines are `SERCBU/SERART` — different column names, same `centre`/`article`
axes.

---

## 6. What this test bed exercises

- **Multi-tenant isolation** on real, colliding ids (the point of the whole fixture).
- **The generic contract/adapter** on three differently-exported versions of one ERP
  shape — mapped by SQL + roles, no per-client Java.
- **Import window** on genuinely old data (bound with a start date).
- **Series building + detection** per tenant once deployed.
- **Budget alignment by axis name**, including a per-client allocation-column difference.

This is unlabelled real data (no planted anomalies) — for a fully known-in-advance
oracle, use `../GroundTruthInami`. This fixture is about **scale and multi-tenancy on
real client data**.
