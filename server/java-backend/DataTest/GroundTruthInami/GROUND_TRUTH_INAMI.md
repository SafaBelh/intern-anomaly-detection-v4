# AnomalyIQ — INAMI-Shaped Ground-Truth

A clean, **fully known-in-advance** dataset that has **INAMI's real ERP structure** (header/detail,
line-grain budget pointer, invoice↔commande many-to-many, `MNTxx` budget summing, `EPFINTSTA`
statuses) but with data we control down to the euro.

**Why it exists — the defense.** On the *real* INAMI dataset we keep seeing empty/flat series and a
0 budget. Is that our engine, or their data? This fixture answers it: it is INAMI's *shape* with
*clean* content. Everything below is verified to work here. Therefore any anomaly that survives on
the real INAMI dataset is provably **their data quality**, not our columns / pairing / contract /
budget summing.

One tenant: **`inamigt`** ("AskGo — INAMI-shaped GT"). Series numbers are identical to the flat
`../GroundTruth` fixture (same amounts, reshaped into header/detail), so they are independently
verified.

---

## 1. Files

| File | Purpose |
|---|---|
| `generate_inami_shaped.py` | Deterministic generator (edit + re-run to regenerate the SQL). |
| `gti_source.sql` | Schema + `tiers` + `budget` + **2021–2025 history**. Load + import → builds the series. |
| `gti_2026_anomalies.sql` | The **2026 "live" rows**. Load *after* series are built, re-import → planted anomalies. |
| `gti_connector.json` | Adapter connector: 3 natural SELECTs + clicked roles; budget aligned **by axis name**. |

### Run
```bash
createdb gt_inami_source && psql -d gt_inami_source -f gti_source.sql
# App: import gti_connector.json → Exécuter on each pipeline (roles pre-filled) → Save
#      → create platform tenant for external id 'inamigt' → deploy (initial import → series built)
psql -d gt_inami_source -f gti_2026_anomalies.sql      # add the live year
# Re-run the pipeline (incremental) → 2026 lines scored → anomalies + alerts
```

---

## 2. Schema — INAMI's real shape (not flat)

```
 FACTURES                                  COMMANDES
 epftet (HEADER)                           epctet (HEADER)
   serepftet  id                             serepctet  id
   sercpttie  supplier acct                  sercpttie  supplier acct
   facdat     date        ── date from       epcdat     date
   locnetmnt  invoice total   HEADER         epcintsta  status (40/50/90/…)
   epfintsta  status                              │ 1→n
       │ 1→n                                      ▼
       ▼                                    epcdet (LINE)
 epfdet (LINE)          ◄── epf_epc_link ──►   serepcdet  id
   serepfdet  id  ← the KEY (one doc = one     serepctet  FK
   serepftet  FK      invoice LINE)            sercbu / serart  ← pointer
   sercbu     centre  ← BUDGET POINTER         locbrumnt  line amount
   serart     article    on the LINE
   sernat/sercfr/sercpt  dims
   locbruliq  line amount ← the monitored €
   budexe     year

 SUPPLIERS: sercpttie → tiecpb.sertie → tiecod.tienom1   (name via 2 joins)
 BUDGET:    sercle · budexe · PERNUM(1..12) · MNTTYP · PTRCLE1..4 · MNT01..MNT20
            allocation = MNT02+MNT04+MNT05+MNT06  WHERE PERNUM=12   (single engagement ceiling)
            the amount is re-posted each quarter (pernum 3,6,9,12); PERNUM=12 = year-end.
            Summing all periods overcounts ~4x here (~17x on real INAMI = the 785-billion bug).
            PTRCLE1 value == SERCBU value, PTRCLE2 == SERART — DIFFERENT column names
```

The document = **one invoice LINE** (`epfdet`). From the header we take only **supplier + date**;
the amount and the budget pointer live on the line. Grain = `epfdet ⋈ epftet`, exactly like real INAMI.

---

## 3. The four things this fixture PROVES (all verified against the loaded DB)

**① Real columns, line grain.** The facture SELECT returns
`serepfdet, facdat, locbruliq, epfintsta, sercbu, serart, sernat, fournisseur` — INAMI's real
column names, one row per line. (Header `100052` explodes into two lines `200052` (10/100) +
`200139` (10/300): **216 headers → 217 lines**.)

**② Budget summing is correct — including the PERNUM filter.** The budget stores the allocation
re-posted quarterly (pernum 3/6/9/12), 432 rows total. The SELECT filters `WHERE pernum = 12` →
36 year-end rows → `MNT02+MNT04+MNT05+MNT06` lands **exactly** on the planted allocations. Summing
all periods instead gives **4× (608 000 vs 152 000 for 2025)** — the same class of mistake that made
real INAMI show 785 B€ (verified: real budget has pernum 1..12, mnttyp=3 only; `pernum=12` totals
~18–27 B€/yr = INAMI's true magnitude, and `MNT02≡MNT03` there so the column choice is not the risk —
the PERNUM filter is). `MNT03` (ordonnancement) and `MNT13/MNT15` (their engagé/liquidé) are present
and deliberately **ignored** — we derive engagé/liquidé from our own clean docs.

| Pointer | MNT02+04+05+06 (alloué) | MNT03 (ordonn.) | MNT13/15 (ignored) |
|---|--:|--:|--:|
| 10 / 100 | **65 000** | 65 000 | 45 500 / 32 500 |
| 20 / 200 | **30 000** | 30 000 | 21 000 / 15 000 |
| 10 / 300 | **9 000** | 9 000 | 6 300 / 4 500 |
| 30 / 300 | **5 000** | 5 000 | 3 500 / 2 500 |
| 30 / 400 | **11 000** | 11 000 | 7 700 / 5 500 |
| 40 / 500 | **32 000** | 32 000 | 22 400 / 16 000 |

**③ Budget aligns to consumption BY AXIS NAME.** Budget columns are `PTRCLE1/PTRCLE2`; the invoice
lines are `SERCBU/SERART`. **Different column names, same axis.** Mapping both to the shared name
`centre`/`article`, the engine's `budget_axis_key` comes out **byte-identical** on both sides:

```
doc side    (sercbu, serart):  centre=10|article=100   centre=20|article=200   …
budget side  (ptrcle1,ptrcle2): centre=10|article=100   centre=20|article=200   …
→ 6 / 6 pointers align.
```
This is the whole reason the axis **name** is not redundant with picking the pointer columns.

**④ Invoice ↔ commande is many-to-many.** `epf_epc_link` has one invoice line settling **2** orders
(`200063`, `200064`) and one order invoiced by **2** lines (`300001`, `300002`) — the real INAMI case,
not a 1:1 shortcut.

---

## 4. Facture series — grouped by [sercbu, serart]  *(identical to ../GroundTruth)*

| Series (sercbu·serart) | Article | n | µ | σ | cv | Seasonal | Notes |
|---|---|--:|--:|--:|--:|:--:|---|
| **10·100** | Loyer | 60 | 5000 | 34 | 0.007 | no | flat; no commande; 2 noise rows dropped |
| **20·200** | Électricité | 60 | 2050 | 328 | 0.16 | **yes** | has commandes; seasonal month means |
| **10·300** | Fournitures | 20 | 2000 | 121 | 0.06 | no | quarterly |
| **30·300** | Fournitures | 20 | 2200 | 104 | 0.05 | no | same article, different centre |
| **30·400** | Maintenance | 30 | 1500 | 34 | 0.02 | no | bimonthly rhythm |
| **40·500** | Conseil | 21 | 3500 | 70 | 0.02 | no | has commandes; +1 duplicate row |

Statuses: `40/50` = FINAL (liquidé), `10` = PROVISIONAL (en cours), `90` = REJECTED (never imported).

## 5. Budget — 2025, per pointer  *(single engagement ceiling)*

| Pointer | Alloué (MNT02+04+05+06) | Liquidé (final lines) | State |
|---|--:|--:|---|
| 10·100 Loyer | 65 000 | ~59 820 | OK |
| 20·200 Électricité | 30 000 | ~24 603 | OK |
| 10·300 Fournitures | 9 000 | ~7 790 | OK |
| **30·300 Fournitures** | **5 000** | **~8 620** | **DÉPASSÉ (172 %)** |
| 30·400 Maintenance | 11 000 | ~9 000 | OK |
| 40·500 Conseil | 32 000 | ~13 880 | Sous-consommé |

## 6. Planted 2026 anomalies *(expected result known in advance)*

| Ref | Doc | Series | Amount | Expected |
|---|---|---|--:|---|
| FAC-ANOM-RENT-CRIT | facture | 10·100 | 7000 | AMOUNT > 5500 → CRITIQUE (100) |
| FAC-ANOM-RENT-ALERT | facture | 10·100 | 5800 | AMOUNT > 5500 → ALERTE (75) |
| FAC-ANOM-ELEC-SEASON | facture | 20·200 (Jul) | 3000 | seasonal exceed → CRITIQUE |
| FAC-ELEC-JUL-OK | facture | 20·200 (Jul) | 1550 | **normal** (July band) → OK |
| FAC-ANOM-FOURN-LOW | facture | 10·300 | 900 | AMOUNT below → anomaly |
| *(maintenance gap)* | facture | 30·400 | — | MISSING / rhythm (no 2026 row) |
| FAC-ANOM-CONS-DUP-A/B | facture | 40·500 | 3500×2 | DUPLICATE |
| CMD-ANOM-VOLUME | commande | 20·200 | 6000 | VOLUME exceed → CRITIQUE |
| CMD-ANOM-MANY-1..5 | commande | 20·200 | 2000×5 | TOO_MANY (5 in one month) |

---

## 7. Volume

History: **217 facture lines** (216 headers), **80 commande lines** (80 headers), **82 links**
(80 base + 2 many-to-many), **432 budget rows** (6 pointers × 6 years × 12 periods; **36 at pernum=12**).
Live year: **8 facture + 6
commande lines** carrying the anomalies. Small enough to reason about by hand; INAMI-shaped enough
to exercise every mechanism the real dataset stresses.
