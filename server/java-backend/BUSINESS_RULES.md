# AnomalyIQ — Business Rules & Engine Constraints

The rules that decide **what the engine keeps, learns, flags, and ignores**.
Written for someone reading the project for the first time. Every threshold below
is the real value in the code (constants are named where they live). For *how* the
code does it, see the engine docs under
[`src/.../engine/`](src/main/java/com/anomaly/detection/engine/ENGINE_README.md).

## 0. The domain in one paragraph

AnomalyIQ ingests recurring business documents (invoices, orders…) from a client's
ERP. Documents that belong together form a **series** (e.g. one supplier on one
cost centre). The engine learns each series' *normal shape* — typical amount,
rhythm, seasonality — and flags documents or periods that break the pattern. Not
everything is flagged, and not everything is even kept: the rules below govern that.

---

## 1. Series lifecycle — LEARNING → READY → DORMANT

A series is in exactly one **state** (`SeriesState`). Thresholds:
`MIN_INVOICES_FOR_READY = 3`, `DORMANT_AFTER_YEARS = 3` (in `SeriesLifecycleService`).

| State | When | Behaviour |
|---|---|---|
| **LEARNING** | Fewer than **3** documents in the series. | Collects documents. **Does NOT flag anomalies** — there's no reliable baseline yet. |
| **READY** | **3 or more** documents, and last activity within the last **3 years**. | Fully active — scores documents and raises anomalies/alerts. |
| **DORMANT** | Last document is **older than 3 years**. | Kept for history but treated as inactive; not scored as live. This is the *"supplier hasn't sent anything in over 3 years"* case. |

The state is (re)computed when series are **confirmed/built**: if the last activity
is older than 3 years → DORMANT; otherwise ≥ 3 docs → READY, else LEARNING.

## 2. When a series is created, and how documents match it

- A document's **identity** is its group key + group-label + group-key extras
  (built from the configured group-by columns — see
  [normalizer](src/main/java/com/anomaly/detection/engine/normalizer/NORMALIZER_README.md)).
- On import, each document is matched to an existing series by that identity.
- **New supplier / new group:** if no series matches, a **new LEARNING series is
  created on the spot** and the document is imported but *not scored* — the series
  starts collecting. It only begins flagging once it reaches READY.
- Matching is on group key **+ extras** (not a display label), so two genuinely
  different flows are never merged into one series.

## 3. What happens to each incoming document (decision order)

```mermaid
flowchart TD
  R[raw row] --> N{normalizes?}
  N -->|no| SK[SKIPPED — see §4]
  N -->|yes| ST{status allowed?}
  ST -->|no| SKs[SKIPPED: STATUS_FILTER]
  ST -->|yes| D{duplicate source key?}
  D -->|yes, unchanged| SKd[SKIPPED: duplicate]
  D -->|yes, changed| RC[RECONCILED: existing doc updated]
  D -->|no| SM{series matches?}
  SM -->|no| NL[new LEARNING series · imported, not scored]
  SM -->|yes| SC{series READY & not back-dated?}
  SC -->|no| AC[imported ACTIVE, not flagged]
  SC -->|yes| SCORED[scored → ACTIVE or ANOMALY]
```

## 4. Rows that are SKIPPED (never become a document)

A skipped row is **not an error** — it's dropped with a reason shown in the run
report. Reasons (in `DocumentNormalizer` + `RunDocumentProcessor`):

| # | Reason | Rule |
|---|---|---|
| 1 | Blank group key | The configured group-by columns produced no identity. |
| 2 | Blank amount | No amount value. |
| 3 | Amount invalid or ≤ 0 | Not a positive number. |
| 4 | Blank date | No business date. |
| 5 | Unparseable date | Not one of the 7 accepted date formats. |
| 6 | Before import start date | Date < `importStartDate` (import window). |
| 7 | After import end date | Date > `importEndDate` (import window). |
| 8 | `STATUS_FILTER` | Source status is not in the pipeline's allowed statuses. |
| 9 | `IMPORT_DUPLICATE` | Same source key seen twice in the batch, or already stored unchanged. |

## 5. Documents marked NOISE (kept, but excluded from the series)

`DocumentStatus.NOISE` — the document is stored but not part of the baseline:

- **Auto (clustering):** when building a series, amounts are clustered; a cluster
  smaller than the minimum size (**`min_cluster_size`, default 3**) is treated as
  noise and dropped from the baseline ("Auto-removed by clustering: cluster below
  the configured minimum size").
- **Manual:** documents the user explicitly excludes during series configuration
  ("Manually excluded during series configuration").

## 6. The learning gate — when an anomaly is (and isn't) raised

During scoring (`DocumentScorer`), a document is flagged as an anomaly **only if all
of these hold**:

1. its score is **> 0**, and
2. it is **not historical** (its date is not before the series' last date — back-fill isn't re-flagged), and
3. the series is **READY** (LEARNING and DORMANT series never flag row anomalies), and
4. the relevant check (`AMOUNT`) is **enabled** for the pipeline.

## 7. Detection rules (the checks)

Which checks run is per-pipeline (`enabledChecks`: AMOUNT / DUPLICATE / MISSING /
VOLUME). Defaults for tolerance: **`tolerancePct = 10%`, `toleranceDays = 10`**.

| Rule | Kind | Fires when | Score / severity |
|---|---|---|---|
| **AMOUNT** | per document | Amount is outside `μ · (1 ± tolerance%)` (seasonal μ used when the series is seasonal). | `60 + overshoot/band × 25`, capped 100. |
| **MISSING** | per series | `today` is past `lastReceipt + medianGap + toleranceDays` (tolerance falls back to `2 × medianGap` if unset) — an expected document never arrived. | 100 · CRITIQUE. |
| **RHYTHM** | per series | A document arrives **closer** than `medianGap − toleranceDays` to the previous one and is **not an exact duplicate** (too early to be the next instalment). | 90 · CRITIQUE. |
| **VOLUME** (seasonal spike) | per series | The period's document count/amount deviates from the **same period in prior years** (z-score once ≥ 2 prior years of history exist). | scaled. |
| **DUPLICATE** | at import | Same source key (or same group key + amount + date) — handled by dedup, not a check class. | suppressed (not imported twice). |

## 8. Scoring, severity, and the alert gate

- Every flagged document produces an **anomaly** (recorded).
- An anomaly becomes a user-facing **alert** only when its **score > 60**
  (`AlertService.createIfNeeded`; `detection.alert-score-threshold = 60`).
- Severity bands: **score 61–85 → ALERTE**, **86–100 → CRITIQUE**, else OK.

## 9. Provisional vs final documents & reconciliation

- A source status in the pipeline's **provisional** list → the document is stored
  as *not final* (a `receivedDate` is set). A status in the **final** list → *final*
  (a `validationDate` is set).
- **Status change on re-pull:** the cursor is widened back to the oldest provisional
  document (capped at **`RECONCILE_WINDOW_DAYS = 366`**) so a provisional→final flip
  on an old document is re-read; the stored document is then updated in place
  (`SOURCE_RECONCILE`) rather than duplicated.

## 10. Deduplication

- Each document has a **source key** — the ERP's natural key, or a fingerprint of
  `groupKey + amount + date` when none exists.
- A document is a duplicate if its source key was already seen **in this batch** or
  is **already stored unchanged**. Duplicates are skipped, not re-imported.
- Duplicate detection is **series-scoped** (group key + amount + date), so identical
  amounts in *different* groups are not falsely merged.

## 11. Import window (start / end date)

A pipeline may set `importStartDate` and/or `importEndDate`. Only documents whose
**business date** falls in the window are imported (enforced at the JDBC query for
databases, and in the normalizer for CSV/API). Null = unbounded on that side. This
is how a client with data since 2013 imports only, say, the last 4 years.

## 12. Series quality & seasonality (baseline building)

Computed by `compute_series.py`:

- **Clusters / regimes:** amounts are split where a gap clearly stands out; multiple
  stable clusters under one key are reported as distinct amount regimes.
- **Seasonality:** a series is seasonal when the average per-month spread is small
  relative to the overall spread (`avg_monthly_std / overall_std < 0.7`); a seasonal
  series scores against the **month's** mean, not the flat mean.
- **Quality flags** shown to warn about a weak series: `low_volume` (**n < 15**),
  `high_cv` (**cv > 0.4**), `cluster_detected` (mixed regimes).

---

## Quick reference — the magic numbers

| Value | Meaning | Where |
|---|---:|---|
| Min documents for READY | **3** | `SeriesLifecycleService.MIN_INVOICES_FOR_READY` |
| Dormant after | **3 years** of inactivity | `SeriesLifecycleService.DORMANT_AFTER_YEARS` |
| Default amount tolerance | **10%** | pipeline config / series |
| Default rhythm tolerance | **10 days** | pipeline config / series |
| Noise cluster size | **< 3** documents dropped | `compute_series.py min_cluster_size` |
| Low-volume warning | **n < 15** | `compute_series.py` |
| High-variability warning | **cv > 0.4** | `compute_series.py` |
| Seasonality threshold | **monthly/overall std < 0.7** | `compute_series.py` |
| Alert threshold | score **> 60** | `detection.alert-score-threshold` |
| ALERTE / CRITIQUE bands | **61–85 / 86–100** | `application.yml` / `detect.py` |
| Provisional re-check window | **366 days** | `ImportCursorResolver.RECONCILE_WINDOW_DAYS` |
