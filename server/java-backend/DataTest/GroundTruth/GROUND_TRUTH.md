# AnomalyIQ — Ground-Truth Database

A compact, **fully known-in-advance** dataset for validating and demoing the whole
product: series learning, tolerance, seasonality, anomalies (factures **and**
commandes), row normalization (skipped / noise / duplicate / unmatched), statuses,
budgets, joins & chain joins, 5-year history, and decoupled series-vs-budget grouping.

One tenant: **`groundtruth`** ("GroundTruth Co"). Every figure below was verified by
running the real engine scripts (`compute_series.py`, `detect.py`) against this data.

---

## 1. Files

| File | Purpose |
|---|---|
| `generate.py` | Deterministic generator (edit here, re-run to regenerate the SQL). |
| `gt_source.sql` | Schema + dimensions + budgets + **2021–2025 history**. Loading + importing this builds the reference series. |
| `gt_2026_anomalies.sql` | The **2026 "live" rows**. Load *after* series are built, then re-import so they are scored → the planted anomalies. |
| `gt_connector.json` | Connector config: series by **[centre_code, article_code]**, budget by **[centre, article]**. |
| `gt_connector_by_supplier.json` | Decoupled variant: series by **supplier**, budget still by **[centre, article]**. |

### How to run
```bash
createdb gt_source && psql -d gt_source -f gt_source.sql
# In the app: import gt_connector.json, review each wizard step, Save,
# create platform tenant for external id 'groundtruth', deploy (initial import) -> series built.
psql -d gt_source -f gt_2026_anomalies.sql      # add the live year
# Re-run the pipeline (incremental import) -> 2026 rows scored -> anomalies + alerts.
```
> Anomalies must be scored against an **already-built** series. In a single bulk import the
> clusterer treats out-of-band amounts as noise, so the 2021–2025 history is imported first
> (builds the series) and the 2026 rows arrive second (get scored). This mirrors real
> incremental imports / manual-add.

---

## 2. Schema & joins (joins are **required**, not cosmetic)

`factures` / `commandes` store only `centre_id`, `article_id`, `supplier_id`. So grouping by
`centre_code` / `article_code` **requires** joining `cost_centres` and `articles`. Three
**2-hop chain joins** feed analytics/display:

```
factures ─┬─ cost_centres ── divisions            (chain: centre → division)
          ├─ articles ────── article_families      (chain: article → family)
          └─ suppliers ───── supplier_categories   (chain: supplier → category)
budgets ── centre_code / article_code (denormalized) + fiscal_year
```

---

## 3. Facture series — grouped by [centre_code, article_code]  *(verified)*

| Series | Article | n | µ (mean) | σ | cv | median gap | Seasonal | Notes |
|---|---|--:|--:|--:|--:|--:|:--:|---|
| **C10·A100** | Loyer | 60 | **5000** | 34 | 0.007 | 31 d | no | flat; **no commande**; 2 rows dropped as noise |
| **C20·A200** | Électricité | 60 | 2050 | 328 | 0.16 | 31 d | **yes** | seasonal; **has commandes** |
| **C10·A300** | Fournitures | 20 | **2000** | 121 | 0.06 | 92 d | no | quarterly, medium spread |
| **C30·A300** | Fournitures | 20 | **2200** | 104 | 0.05 | 92 d | no | same article, different centre |
| **C30·A400** | Maintenance | 30 | **1500** | 34 | 0.02 | 61 d | no | bimonthly (rhythm) |
| **C40·A500** | Conseil | 20 | **3500** | 69 | 0.02 | 92 d | no | has commandes |

**Tolerance proof:** amounts are *not* identical (e.g. Loyer cycles 4960/5035/4975/5045/4985
across years) yet the builder keeps them as **one** series with µ=5000 and a ±10 % band
[4500, 5500]. This is the "120/105/110/95 → one series" case you asked for.

## 4. Commande series — grouped by [centre_code, article_code]  *(verified)*

| Series | n | µ | Seasonal | Statuses |
|---|--:|--:|:--:|---|
| **C20·A200** (Électricité) | 60 | 2050 | yes | LIVRE (history) |
| **C40·A500** (Conseil) | 20 | 3500 | no | LIVRE (history) |

## 5. Seasonality — Électricité monthly reference (µ per month, ±10 % band) *(verified)*

| Month | Jan | Feb | Mar | Apr | May | Jun | **Jul** | Aug | Sep | Oct | Nov | Dec |
|---|--:|--:|--:|--:|--:|--:|--:|--:|--:|--:|--:|--:|
| µ | 2500 | 2430 | 2220 | 2112 | 1888 | 1724 | **1526** | 1618 | 1782 | 2056 | 2294 | 2453 |

Scoring uses the **month's** mean, so a July invoice is compared to ~1526, not the yearly 2050.

---

## 6. Planted anomalies (2026) — expected result **known in advance** *(verified with detect.py)*

| Ref | Doc | Series | Amount | Expected | Score | Severity |
|---|---|---|--:|---|--:|---|
| FAC-ANOM-RENT-CRIT | facture | C10·A100 | 7000 | AMOUNT exceeds 5500 | **100** | CRITIQUE |
| FAC-ANOM-RENT-ALERT | facture | C10·A100 | 5800 | AMOUNT exceeds 5500 | **75** | ALERTE |
| FAC-ANOM-ELEC-SEASON | facture | C20·A200 (Jul) | 3000 | AMOUNT exceeds **1679** (seasonal) | **100** | CRITIQUE |
| FAC-ELEC-JUL-OK | facture | C20·A200 (Jul) | 1550 | **normal** (in July band) | **0** | OK |
| FAC-ANOM-FOURN-LOW | facture | C10·A300 | 900 | AMOUNT below 1800 | **100** | CRITIQUE |
| *(maintenance gap)* | facture | C30·A400 | — | **MISSING / rhythm** (no 2026 doc for a 61-day series) | — | alert |
| FAC-ANOM-CONS-DUP-A/B | facture | C40·A500 | 3500×2 | **DUPLICATE** (same date/amount/supplier) | — | alert |
| CMD-ANOM-VOLUME | commande | C20·A200 (Mar) | 6000 | **VOLUME** exceeds 2442 | **100** | CRITIQUE |
| CMD-ANOM-MANY-1..5 | commande | C20·A200 (Apr) | 2000×5 | **TOO_MANY** (5 orders in one month) | — | alert |

The **July 3000 vs July 1550** pair is the seasonality proof: same series, same month — one
anomalous, one normal — only because scoring uses the seasonal month mean.

---

## 7. Row normalization — classified on first import *(by design)*

| Class | Where | Rows | Why |
|---|---|---|---|
| **SKIPPED** | at import | `FAC-ANNULE-1`, `FAC-ANNULE-2` | status `ANNULE` is not an import status |
| **NOISE / IGNORED** | series build | 2 Loyer rows @ ~500 | tiny off-scale cluster (<3) dropped by the clusterer ("Cleaned: 2 noise documents removed") |
| **DUPLICATE** | at import | `FAC-DUP` (2024-05-12) | exact copy of an existing consulting facture |
| **UNMATCHED / insufficient** | series build | `FAC-ONEOFF-1/2` (C90·A900) | only 2 one-off rows → no real series |

## 8. Statuses → budget effect

`factures`: `BROUILLON` = provisional (**facture en cours**), `COMPTABILISE`/`COMPTABILISE_CMD`
= final (**liquidé**). `commandes`: `EN_COURS` = **engagé ouvert**, `LIVRE` = **engagé livré**.
2026 adds a `BROUILLON` rent invoice to show provisional (not yet liquidated) consumption.

## 9. Budget — 2025, per pointer [centre·article] *(verified)*

| Pointer | Alloué | Liquidé (final factures) | Engagé livré (commandes) | State |
|---|--:|--:|--:|---|
| C10·A100 Loyer | 65 000 | 59 820 | — | OK (92 %) |
| C20·A200 Électricité | 30 000 | 24 603 | 24 603 | OK (82 %) |
| C10·A300 Fournitures | 9 000 | 7 790 | — | OK (87 %) |
| **C30·A300 Fournitures** | **5 000** | **8 620** | — | **DÉPASSÉ (172 %)** |
| C30·A400 Maintenance | 11 000 | 9 000 | — | OK (82 %) |
| C40·A500 Conseil | 32 000 | 13 880 | 13 880 | Sous-consommé (43 %) |

C30·A300 is a deliberate **over-budget (dépassement)** pointer; C40·A500 is deliberately
under-consumed — so the budget views show a full range of states.

## 10. Decoupled grouping — series by supplier (2nd config) *(verified)*

Import `gt_connector_by_supplier.json` (series `groupBy=[supplier]`; budget unchanged):

| Supplier series | n | µ | vs centre/article grouping |
|---|--:|--:|---|
| Foncia SA | 60 | 5000 | = C10·A100 |
| EDF Pro | 60 | 2050 | = C20·A200 (seasonal) |
| **Bureau Vallée** | 40 | **2100** | **merges C10·A300 + C30·A300** (2 series → 1) |
| TechMaint SARL | 30 | 1500 | = C30·A400 |
| McKinsey & Co / Sopra Steria | 10 / 11 | 3500 | **splits C40·A500** by supplier (1 series → 2) |

The budget still tracks **C10·A300, C30·A300 and C40·A500** separately. So the series
pointers (by supplier) and the budget pointers (by centre·article) genuinely differ — the
series are *not* the same as the budget pointers.

---

## 11. Volume

History: **217 factures**, **80 commandes**, **36 budget lines** (6 pointers × 6 years,
2021–2026). Live year: **8 factures + 6 commandes** carrying the anomalies. Six facture
series + two commande series — small enough to reason about by hand, rich enough to exercise
every feature.
