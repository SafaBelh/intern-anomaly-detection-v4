# -*- coding: utf-8 -*-
"""
Ground-truth generator for the AnomalyIQ demo/validation database.

Emits two SQL files into this folder:
  gt_source.sql          -- schema + dimensions + budgets + 2021..2025 HISTORY
                            (+ the noise / skipped / duplicate / unmatched rows).
                            Importing this builds the reference series.
  gt_2026_anomalies.sql   -- the 2026 "live" rows that, scored against the already
                            built series, produce the planted anomalies.

It also prints the EXPECTED per-series statistics (mu / sigma / seasonality /
median gap) so GROUND_TRUTH.md can be filled with numbers that are known in
advance and match what compute_series.py computes.

Deterministic: no randomness, so results are reproducible.
"""
import math, io
from datetime import date, timedelta
from collections import defaultdict

TENANT = "groundtruth"

# ---------------------------------------------------------------- dimensions
divisions = [(1, "Operations"), (2, "Support")]
centres = [  # centre_id, code, name, division_id
    (10, "C10", "Siege",       1),
    (20, "C20", "Usine",       1),
    (30, "C30", "Logistique",  2),
    (40, "C40", "Direction",   2),
    (90, "C90", "Divers",      2),   # one-off -> UNMATCHED
]
families = [(1, "Immobilier"), (2, "Energie"), (3, "Fournitures"), (4, "Services")]
articles = [  # article_id, code, name, family_id
    (100, "A100", "Loyer",             1),
    (200, "A200", "Electricite",       2),
    (300, "A300", "Fournitures bureau",3),
    (400, "A400", "Maintenance",       4),
    (500, "A500", "Conseil",           4),
    (900, "A900", "Exceptionnel",      4),   # one-off -> UNMATCHED
]
categories = [(1, "Immobilier"), (2, "Utilities"), (3, "Fournisseurs generaux"), (4, "Cabinets conseil")]
suppliers = [  # supplier_id, name, category_id
    (1, "Foncia SA",      1),
    (2, "EDF Pro",        2),
    (3, "Bureau Vallee",  3),
    (4, "TechMaint SARL", 4),
    (5, "McKinsey & Co",  4),
    (6, "Sopra Steria",   4),
]

HIST_YEARS = range(2021, 2026)   # 2021..2025 inclusive (5 years of history)

# ---------------------------------------------------------------- helpers
def mean(xs): return sum(xs) / len(xs) if xs else 0.0
def std(xs):
    if len(xs) < 2: return 0.0
    m = mean(xs); return math.sqrt(sum((x - m) ** 2 for x in xs) / (len(xs) - 1))

fac_rows = []   # dicts
cmd_rows = []
_fid = [0]; _cid = [0]
def add_fac(d, amount, status, centre_id, article_id, supplier_id, commande_id=None, ref=None):
    _fid[0] += 1
    fac_rows.append(dict(facture_id=_fid[0], invoice_date=d, amount=amount, status=status,
                         centre_id=centre_id, article_id=article_id, supplier_id=supplier_id,
                         commande_id=commande_id, reference=ref or f"FAC-{_fid[0]:04d}"))
    return _fid[0]
def add_cmd(d, amount, status, centre_id, article_id, supplier_id, ref=None):
    _cid[0] += 1
    cmd_rows.append(dict(commande_id=_cid[0], order_date=d, amount=amount, status=status,
                         centre_id=centre_id, article_id=article_id, supplier_id=supplier_id,
                         reference=ref or f"CMD-{_cid[0]:04d}"))
    return _cid[0]

def months(year, day, only=None):
    for m in range(1, 13):
        if only and m not in only: continue
        yield date(year, m, min(day, 28))

# small deterministic wobble cycles (kept within tolerance so they stay ONE series)
WOB = [0, 50, -50, 20, -20, 40, -40, 30, -30, 10, -10, 5]
def wob(i, scale=1.0): return WOB[i % len(WOB)] * scale

# Year-driven wobble: makes the spread come from YEAR-to-year (within the same calendar
# month) rather than month-to-month, so a flat series is correctly detected as NON-seasonal.
YWOB = {2021: -40, 2022: 35, 2023: -25, 2024: 45, 2025: -15}
def yw(y, scale=1.0): return YWOB[y] * scale

# ---------------------------------------------------------------- F1 Loyer C10/A100 (monthly, flat ~5000, no commande, final)
for y in HIST_YEARS:
    for d in months(y, 4):
        add_fac(d, 5000 + yw(y), "COMPTABILISE", 10, 100, 1)
# NOISE: two off-scale rent rows -> dropped as noise/ignored by the clusterer
add_fac(date(2022, 6, 4), 500, "COMPTABILISE", 10, 100, 1, ref="FAC-NOISE-1")
add_fac(date(2023, 9, 4), 520, "COMPTABILISE", 10, 100, 1, ref="FAC-NOISE-2")

# ---------------------------------------------------------------- F2 Electricite C20/A200 (monthly, seasonal, has commande, final)
# Seasonal but with month-to-month steps kept under the clustering floor (mean*tol% ~= 200),
# so the engine sees ONE seasonal series (not several amount regimes) yet still detects
# seasonality (each month is consistent across years, the year is not).
ELEC = {1:2500,2:2400,3:2250,4:2100,5:1900,6:1700,7:1550,8:1600,9:1800,10:2050,11:2300,12:2450}
i = 0
for y in HIST_YEARS:
    for m in range(1, 13):
        d = date(y, m, 8)
        cid = add_cmd(date(y, m, 1), ELEC[m] + wob(i, 0.5), "LIVRE", 20, 200, 2)
        add_fac(d, ELEC[m] + wob(i, 0.6), "COMPTABILISE", 20, 200, 2, commande_id=cid); i += 1

# ---------------------------------------------------------------- F3 Fournitures (quarterly ~2000 +-15%), appears in C10 AND C30 (same supplier) -> decoupled demo
for y in HIST_YEARS:
    for d in months(y, 15, only=[3, 6, 9, 12]):
        add_fac(d, 2000 + yw(y, 3.5), "COMPTABILISE", 10, 300, 3)
for y in HIST_YEARS:
    for d in months(y, 17, only=[3, 6, 9, 12]):
        add_fac(d, 2200 + yw(y, 3.0), "COMPTABILISE", 30, 300, 3)

# ---------------------------------------------------------------- F4 Maintenance C30/A400 (bimonthly ~1500, no commande, final)
MAINT = [1500, 1450, 1550, 1480, 1520, 1500, 1460, 1540]
i = 0
for y in HIST_YEARS:
    for d in months(y, 10, only=[1, 3, 5, 7, 9, 11]):
        add_fac(d, MAINT[i % len(MAINT)], "COMPTABILISE", 30, 400, 4); i += 1

# ---------------------------------------------------------------- F5 Consulting C40/A500 (~ every 2-3 months ~3500, has commande, final) + DUPLICATE
i = 0
for y in HIST_YEARS:
    for d in months(y, 12, only=[2, 5, 8, 11]):
        amt = 3500 + yw(y, 2); sup = 5 if i % 2 == 0 else 6
        cid = add_cmd(date(d.year, d.month, 1), amt, "LIVRE", 40, 500, sup)
        add_fac(d, amt, "COMPTABILISE", 40, 500, sup, commande_id=cid); i += 1
# DUPLICATE at import: exact repeat of the 2024-05-12 consulting facture (same date/amount/supplier)
add_fac(date(2024, 5, 12), 3500 + yw(2024, 2), "COMPTABILISE", 40, 500, 6, ref="FAC-DUP")

# ---------------------------------------------------------------- SKIPPED: cancelled rows (status not in import statuses)
add_fac(date(2024, 6, 4), 5000, "ANNULE", 10, 100, 1, ref="FAC-ANNULE-1")
add_fac(date(2025, 2, 8), 2900, "ANNULE", 20, 200, 2, ref="FAC-ANNULE-2")

# ---------------------------------------------------------------- UNMATCHED: one-off centre/article, too few rows for a series
add_fac(date(2024, 7, 3), 9999, "COMPTABILISE", 90, 900, 6, ref="FAC-ONEOFF-1")
add_fac(date(2025, 8, 3), 8888, "COMPTABILISE", 90, 900, 6, ref="FAC-ONEOFF-2")

# ---------------------------------------------------------------- budgets (per centre/article/year)
BUDGET = {  # (centre_id, article_id): annual allocation
    (10, 100): 65000, (20, 200): 30000, (10, 300): 9000,
    (30, 300): 5000,  (30, 400): 11000, (40, 500): 32000,
}
CCODE = {c[0]: c[1] for c in centres}
ACODE = {a[0]: a[1] for a in articles}
budget_rows = []
_bid = [0]
for y in list(HIST_YEARS) + [2026]:
    for (cid, aid), amt in BUDGET.items():
        _bid[0] += 1
        budget_rows.append(dict(budget_id=_bid[0], fiscal_year=y, centre_id=cid, article_id=aid,
                                centre_code=CCODE[cid], article_code=ACODE[aid],
                                allocated_amount=amt, label=f"Budget {CCODE[cid]}/{ACODE[aid]} {y}", currency="EUR"))

# ================================================================ 2026 anomalies
anom_fac = []; anom_cmd = []
def afac(d, amount, status, centre_id, article_id, supplier_id, commande_id=None, ref=None, note=""):
    _fid[0] += 1
    anom_fac.append((dict(facture_id=_fid[0], invoice_date=d, amount=amount, status=status,
                          centre_id=centre_id, article_id=article_id, supplier_id=supplier_id,
                          commande_id=commande_id, reference=ref or f"FAC-{_fid[0]:04d}"), note))
def acmd(d, amount, status, centre_id, article_id, supplier_id, ref=None, note=""):
    _cid[0] += 1
    anom_cmd.append((dict(commande_id=_cid[0], order_date=d, amount=amount, status=status,
                          centre_id=centre_id, article_id=article_id, supplier_id=supplier_id,
                          reference=ref or f"CMD-{_cid[0]:04d}"), note))

afac(date(2026,1,4), 5000, "BROUILLON", 10,100,1, note="NORMAL provisional rent")
afac(date(2026,2,4), 7000, "COMPTABILISE", 10,100,1, ref="FAC-ANOM-RENT-CRIT", note="AMOUNT EXCEEDS -> CRITIQUE (band 4500..5500)")
afac(date(2026,3,4), 5800, "COMPTABILISE", 10,100,1, ref="FAC-ANOM-RENT-ALERT", note="AMOUNT EXCEEDS -> ALERTE (5800 vs max 5500)")
afac(date(2026,7,8), 3000, "COMPTABILISE", 20,200,2, ref="FAC-ANOM-ELEC-SEASON", note="SEASONAL AMOUNT: 3000 in July (mu_jul~1150) -> CRITIQUE")
afac(date(2026,7,20),1550, "COMPTABILISE", 20,200,2, ref="FAC-ELEC-JUL-OK", note="CONTRAST: 1550 in July -> normal (seasonal band ~1400..1700)")
afac(date(2026,6,15), 900,  "COMPTABILISE", 10,300,3, ref="FAC-ANOM-FOURN-LOW", note="AMOUNT BELOW: 900 vs min ~1700 -> anomaly")
# F4 maintenance MISSING: NO 2026 maintenance rows on purpose -> rhythm/missing anomaly
afac(date(2026,2,12),3500, "COMPTABILISE", 40,500,5, ref="FAC-ANOM-CONS-DUP-A", note="DUPLICATE pair A")
afac(date(2026,2,12),3500, "COMPTABILISE", 40,500,5, ref="FAC-ANOM-CONS-DUP-B", note="DUPLICATE pair B (same date/amount/supplier)")
# commande anomalies
acmd(date(2026,3,1), 6000, "EN_COURS", 20,200,2, ref="CMD-ANOM-VOLUME", note="VOLUME: 6000 vs ~2000 series")
for k in range(5):
    acmd(date(2026,4,3+k), 2000, "EN_COURS", 20,200,2, ref=f"CMD-ANOM-MANY-{k+1}", note="TOO_MANY: 5 orders in one month")

# ================================================================ SQL emit
def q(v):
    if v is None: return "NULL"
    if isinstance(v, (int, float)): return repr(v)
    if isinstance(v, date): return f"'{v.isoformat()}'"
    return "'" + str(v).replace("'", "''") + "'"

def emit_dims(o):
    o.write("DROP TABLE IF EXISTS factures, commandes, budgets, suppliers, supplier_categories,\n")
    o.write("  cost_centres, divisions, articles, article_families, fiscal_years CASCADE;\n\n")
    o.write("CREATE TABLE divisions (division_id int primary key, division_name text);\n")
    o.write("CREATE TABLE cost_centres (centre_id int primary key, centre_code text, centre_name text, division_id int);\n")
    o.write("CREATE TABLE article_families (family_id int primary key, family_name text);\n")
    o.write("CREATE TABLE articles (article_id int primary key, article_code text, article_name text, family_id int);\n")
    o.write("CREATE TABLE supplier_categories (category_id int primary key, category_name text);\n")
    o.write("CREATE TABLE suppliers (supplier_id int primary key, name text, category_id int);\n")
    o.write("CREATE TABLE fiscal_years (year int primary key, start_date date, end_date date, status text);\n")
    o.write("CREATE TABLE budgets (budget_id int primary key, tenant_id text, fiscal_year int,\n"
            "  centre_id int, article_id int, centre_code text, article_code text,\n"
            "  allocated_amount double precision, label text, currency text);\n")
    o.write("CREATE TABLE commandes (commande_id int primary key, tenant_id text, order_date date, amount double precision,\n"
            "  status text, centre_id int, article_id int, supplier_id int, reference text);\n")
    o.write("CREATE TABLE factures (facture_id int primary key, tenant_id text, invoice_date date, amount double precision,\n"
            "  status text, centre_id int, article_id int, supplier_id int, commande_id int, reference text);\n\n")
    for r in divisions: o.write(f"INSERT INTO divisions VALUES ({r[0]},{q(r[1])});\n")
    for r in centres: o.write(f"INSERT INTO cost_centres VALUES ({r[0]},{q(r[1])},{q(r[2])},{r[3]});\n")
    for r in families: o.write(f"INSERT INTO article_families VALUES ({r[0]},{q(r[1])});\n")
    for r in articles: o.write(f"INSERT INTO articles VALUES ({r[0]},{q(r[1])},{q(r[2])},{r[3]});\n")
    for r in categories: o.write(f"INSERT INTO supplier_categories VALUES ({r[0]},{q(r[1])});\n")
    for r in suppliers: o.write(f"INSERT INTO suppliers VALUES ({r[0]},{q(r[1])},{r[2]});\n")
    for y in list(HIST_YEARS)+[2026]:
        o.write(f"INSERT INTO fiscal_years VALUES ({y},'{y}-01-01','{y}-12-31','{'OPEN' if y==2026 else 'CLOSED'}');\n")
    for r in budget_rows:
        o.write(f"INSERT INTO budgets VALUES ({r['budget_id']},{q(TENANT)},{r['fiscal_year']},"
                f"{r['centre_id']},{r['article_id']},{q(r['centre_code'])},{q(r['article_code'])},"
                f"{r['allocated_amount']},{q(r['label'])},{q(r['currency'])});\n")

def emit_fac(o, rows):
    for r in rows:
        o.write(f"INSERT INTO factures VALUES ({r['facture_id']},{q(TENANT)},{q(r['invoice_date'])},"
                f"{r['amount']},{q(r['status'])},{r['centre_id']},{r['article_id']},{r['supplier_id']},"
                f"{q(r['commande_id'])},{q(r['reference'])});\n")

def emit_cmd(o, rows):
    for r in rows:
        o.write(f"INSERT INTO commandes VALUES ({r['commande_id']},{q(TENANT)},{q(r['order_date'])},"
                f"{r['amount']},{q(r['status'])},{r['centre_id']},{r['article_id']},{r['supplier_id']},"
                f"{q(r['reference'])});\n")

import os
here = os.path.dirname(os.path.abspath(__file__))
with open(os.path.join(here, "gt_source.sql"), "w", encoding="utf-8", newline="\n") as o:
    o.write("-- GroundTruth source DB: schema + dimensions + budgets + 2021..2025 history.\n")
    o.write("-- Usage: createdb gt_source && psql -d gt_source -f gt_source.sql\n\n")
    emit_dims(o)
    o.write("\n-- factures history\n"); emit_fac(o, fac_rows)
    o.write("\n-- commandes history\n"); emit_cmd(o, cmd_rows)

with open(os.path.join(here, "gt_2026_anomalies.sql"), "w", encoding="utf-8", newline="\n") as o:
    o.write("-- GroundTruth 2026 live rows. Load AFTER the initial import has built the series,\n")
    o.write("-- then run an incremental import so each row is scored against its series.\n\n")
    o.write("-- factures (2026)\n")
    for r, note in anom_fac: o.write(f"-- {note}\n"); emit_fac(o, [r])
    o.write("\n-- commandes (2026)\n")
    for r, note in anom_cmd: o.write(f"-- {note}\n"); emit_cmd(o, [r])

# ================================================================ expected stats
def series_stats(rows_amounts_dates, label):
    amts = [a for a, _ in rows_amounts_dates]
    ds = sorted(d for _, d in rows_amounts_dates)
    gaps = [(ds[i]-ds[i-1]).days for i in range(1, len(ds))]
    by_m = defaultdict(list)
    for a, d in rows_amounts_dates: by_m[d.month].append(a)
    monthly_std = [std(by_m[m]) for m in by_m]
    ov = std(amts)
    seasonal = (sum(monthly_std)/len(monthly_std) / ov < 0.7) if ov else False
    print(f"  {label:24s} n={len(amts):3d}  mu={mean(amts):8.1f}  sigma={std(amts):7.1f}  "
          f"cv={ (std(amts)/mean(amts) if mean(amts) else 0):.3f}  medgap={ (sorted(gaps)[len(gaps)//2] if gaps else 0):4d}d  seasonal={seasonal}")

def collect(centre_id, article_id):
    return [(r['amount'], r['invoice_date']) for r in fac_rows
            if r['centre_id']==centre_id and r['article_id']==article_id
            and r['status'] != 'ANNULE'
            and r['reference'] not in ('FAC-NOISE-1','FAC-NOISE-2')]

print("EXPECTED FACTURE SERIES (grouped by centre_code|article_code), history only:")
series_stats(collect(10,100), "C10/A100 Loyer")
series_stats(collect(20,200), "C20/A200 Electricite")
series_stats(collect(10,300), "C10/A300 Fournitures")
series_stats(collect(30,300), "C30/A300 Fournitures")
series_stats(collect(30,400), "C30/A400 Maintenance")
series_stats(collect(40,500), "C40/A500 Conseil")
print(f"\nHistory rows: factures={len(fac_rows)} commandes={len(cmd_rows)} budgets={len(budget_rows)}")
print(f"2026 rows: factures={len(anom_fac)} commandes={len(anom_cmd)}")
print("Electricite monthly mu (seasonal ref):", {m: ELEC[m] for m in range(1,13)})
