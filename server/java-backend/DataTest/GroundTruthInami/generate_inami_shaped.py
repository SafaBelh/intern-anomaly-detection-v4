# -*- coding: utf-8 -*-
"""
INAMI-SHAPED Ground-Truth generator.

Purpose: prove — on CLEAN, fully-known data — that everything INAMI's real ERP
structure stresses works correctly end to end, so that any weirdness left on the
real INAMI dataset is provably THEIR data quality, not our engine.

It reuses the SAME verified series/anomalies as ../GroundTruth (identical mu/sigma/
rhythm), but emits them through INAMI's real shape instead of flat tables:

  epftet (facture HEADER)  1─►n  epfdet (facture LINE)   -- pointer [sercbu,serart] on the LINE
  epctet (commande HEADER) 1─►n  epcdet (commande LINE)
  epf_epc_link (LINE <─many:many─> LINE)   -- an invoice line can settle several orders & vice-versa
  tiecpb ─► tiecod                         -- supplier name via 2 joins (sercpttie ► sertie ► tienom1)
  budget (sercle, budexe, PTRCLE1..4, MNT01..MNT20)
          allocation = MNT02+MNT04+MNT05+MNT06   (single "engagement" ceiling)
          PTRCLE1 == a line's SERCBU value, PTRCLE2 == SERART value, but DIFFERENT column names
          => the two sides only align through the shared axis NAME (centre / article).

Emits:  gti_source.sql            (schema + tiers + budget + 2021..2025 history)
        gti_2026_anomalies.sql    (the 2026 "live" rows, scored after series are built)
Deterministic: no randomness.
"""
import os
from datetime import date
from collections import defaultdict

TENANT = "inamigt"   # external tenant id for the INAMI-shaped GT tenant

# ── dimensions (same codes as ../GroundTruth; here they are RAW numeric like INAMI) ──
# centre_id -> SERCBU value ; article_id -> SERART value.
CENTRES = {10: "Siege", 20: "Usine", 30: "Logistique", 40: "Direction", 90: "Divers"}
ARTICLES = {100: "Loyer", 200: "Electricite", 300: "Fournitures", 400: "Maintenance", 500: "Conseil", 900: "Exceptionnel"}
ARTICLE_FAMILY = {100: 1, 200: 2, 300: 3, 400: 4, 500: 4, 900: 4}   # -> SERNAT = 'NAT'+family
SUPPLIERS = {1: "Foncia SA", 2: "EDF Pro", 3: "Bureau Vallee", 4: "TechMaint SARL", 5: "McKinsey & Co", 6: "Sopra Steria"}

# INAMI status codes: {40,50}=FINAL, 90=REJECTED, else PROVISIONAL (same CASE as the real EPFINTSTA/EPCINTSTA).
FAC_STA = {"COMPTABILISE": "40", "BROUILLON": "10", "ANNULE": "90"}
CMD_STA = {"LIVRE": "50", "EN_COURS": "10", "ANNULE": "90"}

HIST_YEARS = range(2021, 2026)

# ── build the verified series (copied deterministically from ../GroundTruth/generate.py) ──
fac_rows = []   # dict(fid, d, amount, status, centre, article, supplier, ref, commande_fid)
cmd_rows = []
_fid = [0]; _cid = [0]
def add_fac(d, amount, status, centre, article, supplier, commande_id=None, ref=None):
    _fid[0] += 1
    fac_rows.append(dict(fid=_fid[0], d=d, amount=amount, status=status, centre=centre,
                         article=article, supplier=supplier, commande_id=commande_id,
                         ref=ref or f"FAC-{_fid[0]:04d}"))
    return _fid[0]
def add_cmd(d, amount, status, centre, article, supplier, ref=None):
    _cid[0] += 1
    cmd_rows.append(dict(cid=_cid[0], d=d, amount=amount, status=status, centre=centre,
                         article=article, supplier=supplier, ref=ref or f"CMD-{_cid[0]:04d}"))
    return _cid[0]
def months(year, day, only=None):
    for m in range(1, 13):
        if only and m not in only: continue
        yield date(year, m, min(day, 28))
WOB = [0, 50, -50, 20, -20, 40, -40, 30, -30, 10, -10, 5]
def wob(i, scale=1.0): return WOB[i % len(WOB)] * scale
YWOB = {2021: -40, 2022: 35, 2023: -25, 2024: 45, 2025: -15}
def yw(y, scale=1.0): return YWOB[y] * scale

# F1 Loyer 10/100 (monthly ~5000, no commande, final)
for y in HIST_YEARS:
    for d in months(y, 4):
        add_fac(d, 5000 + yw(y), "COMPTABILISE", 10, 100, 1)
add_fac(date(2022, 6, 4), 500, "COMPTABILISE", 10, 100, 1, ref="FAC-NOISE-1")
add_fac(date(2023, 9, 4), 520, "COMPTABILISE", 10, 100, 1, ref="FAC-NOISE-2")
# F2 Electricite 20/200 (monthly, seasonal, has commande)
ELEC = {1:2500,2:2400,3:2250,4:2100,5:1900,6:1700,7:1550,8:1600,9:1800,10:2050,11:2300,12:2450}
i = 0
for y in HIST_YEARS:
    for m in range(1, 13):
        d = date(y, m, 8)
        cid = add_cmd(date(y, m, 1), ELEC[m] + wob(i, 0.5), "LIVRE", 20, 200, 2)
        add_fac(d, ELEC[m] + wob(i, 0.6), "COMPTABILISE", 20, 200, 2, commande_id=cid); i += 1
# F3 Fournitures quarterly, appears in 10 AND 30 (same supplier) -> decoupled demo
for y in HIST_YEARS:
    for d in months(y, 15, only=[3, 6, 9, 12]):
        add_fac(d, 2000 + yw(y, 3.5), "COMPTABILISE", 10, 300, 3)
for y in HIST_YEARS:
    for d in months(y, 17, only=[3, 6, 9, 12]):
        add_fac(d, 2200 + yw(y, 3.0), "COMPTABILISE", 30, 300, 3)
# F4 Maintenance 30/400 (bimonthly ~1500, no commande)
MAINT = [1500, 1450, 1550, 1480, 1520, 1500, 1460, 1540]
i = 0
for y in HIST_YEARS:
    for d in months(y, 10, only=[1, 3, 5, 7, 9, 11]):
        add_fac(d, MAINT[i % len(MAINT)], "COMPTABILISE", 30, 400, 4); i += 1
# F5 Consulting 40/500 (~every 2-3 months ~3500, has commande) + DUPLICATE
i = 0
for y in HIST_YEARS:
    for d in months(y, 12, only=[2, 5, 8, 11]):
        amt = 3500 + yw(y, 2); sup = 5 if i % 2 == 0 else 6
        cid = add_cmd(date(d.year, d.month, 1), amt, "LIVRE", 40, 500, sup)
        add_fac(d, amt, "COMPTABILISE", 40, 500, sup, commande_id=cid); i += 1
add_fac(date(2024, 5, 12), 3500 + yw(2024, 2), "COMPTABILISE", 40, 500, 6, ref="FAC-DUP")
# SKIPPED (cancelled)
add_fac(date(2024, 6, 4), 5000, "ANNULE", 10, 100, 1, ref="FAC-ANNULE-1")
add_fac(date(2025, 2, 8), 2900, "ANNULE", 20, 200, 2, ref="FAC-ANNULE-2")
# UNMATCHED one-offs
add_fac(date(2024, 7, 3), 9999, "COMPTABILISE", 90, 900, 6, ref="FAC-ONEOFF-1")
add_fac(date(2025, 8, 3), 8888, "COMPTABILISE", 90, 900, 6, ref="FAC-ONEOFF-2")

# budgets: (centre, article) -> annual allocation ; single engagement ceiling
BUDGET = {(10,100):65000, (20,200):30000, (10,300):9000, (30,300):5000, (30,400):11000, (40,500):32000}

# ── 2026 live rows (planted anomalies) ──
anom_fac = []; anom_cmd = []
def afac(d, amount, status, centre, article, supplier, commande_id=None, ref=None, note=""):
    _fid[0] += 1
    anom_fac.append((dict(fid=_fid[0], d=d, amount=amount, status=status, centre=centre,
                          article=article, supplier=supplier, commande_id=commande_id,
                          ref=ref or f"FAC-{_fid[0]:04d}"), note))
def acmd(d, amount, status, centre, article, supplier, ref=None, note=""):
    _cid[0] += 1
    anom_cmd.append((dict(cid=_cid[0], d=d, amount=amount, status=status, centre=centre,
                          article=article, supplier=supplier, ref=ref or f"CMD-{_cid[0]:04d}"), note))
# ── 2026 NORMAL consumption (Jan..Jul = the current live year, mid-2026) ──
# Without this the BUDGET view (exercice 2026) has allocations but 0 spend. This fills it.
for m in range(1, 8):
    afac(date(2026, m, 4), 5000, "COMPTABILISE", 10, 100, 1, note="2026 loyer normal")
for m in range(1, 8):
    acmd(date(2026, m, 1), ELEC[m], "LIVRE", 20, 200, 2, note="2026 elec cmd")
    afac(date(2026, m, 8), ELEC[m], "COMPTABILISE", 20, 200, 2, note="2026 elec normal")
for m in (3, 6):
    afac(date(2026, m, 15), 2000, "COMPTABILISE", 10, 300, 3, note="2026 fournitures C10")
for m in (3, 6, 7):   # 3 x 2200 = 6600 > 5000 alloue -> DEPASSEMENT on 30/300
    afac(date(2026, m, 17), 2200, "COMPTABILISE", 30, 300, 3, note="2026 fournitures C30 depassement")
for m in (2, 5):
    acmd(date(2026, m, 1), 3500, "LIVRE", 40, 500, 5, note="2026 conseil cmd")
    afac(date(2026, m, 12), 3500, "COMPTABILISE", 40, 500, 5, note="2026 conseil normal")
# 30/400 maintenance intentionally ABSENT in 2026 -> the MISSING / rhythm demo.

afac(date(2026,1,4), 5000, "BROUILLON", 10,100,1, note="NORMAL provisional rent (facture en cours)")
afac(date(2026,2,4), 7000, "COMPTABILISE", 10,100,1, ref="FAC-ANOM-RENT-CRIT", note="AMOUNT EXCEEDS -> CRITIQUE (band 4500..5500)")
afac(date(2026,3,4), 5800, "COMPTABILISE", 10,100,1, ref="FAC-ANOM-RENT-ALERT", note="AMOUNT EXCEEDS -> ALERTE")
afac(date(2026,7,8), 3000, "COMPTABILISE", 20,200,2, ref="FAC-ANOM-ELEC-SEASON", note="SEASONAL: 3000 in July -> CRITIQUE")
afac(date(2026,7,20),1550, "COMPTABILISE", 20,200,2, ref="FAC-ELEC-JUL-OK", note="CONTRAST: 1550 in July -> normal")
afac(date(2026,6,15), 900,  "COMPTABILISE", 10,300,3, ref="FAC-ANOM-FOURN-LOW", note="AMOUNT BELOW -> anomaly")
afac(date(2026,2,12),3500, "COMPTABILISE", 40,500,5, ref="FAC-ANOM-CONS-DUP-A", note="DUPLICATE pair A")
afac(date(2026,2,12),3500, "COMPTABILISE", 40,500,5, ref="FAC-ANOM-CONS-DUP-B", note="DUPLICATE pair B")
acmd(date(2026,3,1), 6000, "EN_COURS", 20,200,2, ref="CMD-ANOM-VOLUME", note="VOLUME: 6000 vs ~2000")
for k in range(5):
    acmd(date(2026,4,3+k), 2000, "EN_COURS", 20,200,2, ref=f"CMD-ANOM-MANY-{k+1}", note="TOO_MANY: 5 orders/month")

# ════════════════════════════════════════════════════════ reshape into INAMI shape
# header id spaces (keep them visually distinct)
H = lambda fid: 100000 + fid            # serepftet  (facture header)
L = lambda fid: 200000 + fid            # serepfdet  (facture line)
CH = lambda cid: 400000 + cid           # serepctet  (commande header)
CL = lambda cid: 300000 + cid           # serepcdet  (commande line)
SCPTTIE = lambda sup: 44000000 + sup    # supplier accounting account
SERTIE = lambda sup: 5000 + sup         # supplier master id

# Multi-line-header PROOF: merge two history factures under one shared header so that
# one EPFTET explodes into two EPFDET lines on DIFFERENT pointers (both still score
# into their own series). We pick the 2025-04 Loyer line + the 2025-03 Fournitures line.
def find(ref_pred):
    return next(r for r in fac_rows if ref_pred(r))
combo_a = find(lambda r: r["centre"]==10 and r["article"]==100 and r["d"]==date(2025,4,4))
combo_b = find(lambda r: r["centre"]==10 and r["article"]==300 and r["d"]==date(2025,3,15))
COMBINED = {combo_b["fid"]: combo_a["fid"]}   # line of combo_b rides on combo_a's header

def header_of(r):
    """serepftet a facture line belongs to (its own, unless merged into a shared header)."""
    return H(COMBINED.get(r["fid"], r["fid"]))

def q(v):
    if v is None: return "NULL"
    if isinstance(v, (int, float)): return repr(v)
    if isinstance(v, date): return f"'{v.isoformat()}'"
    return "'" + str(v).replace("'", "''") + "'"

def emit_schema(o):
    o.write("DROP TABLE IF EXISTS epfdet, epftet, epcdet, epctet, epf_epc_link, tiecpb, tiecod, budget CASCADE;\n\n")
    o.write("CREATE TABLE tiecod (sertie int primary key, tienom1 text, tienom2 text);\n")
    o.write("CREATE TABLE tiecpb (sercpttie int primary key, sertie int);\n")
    o.write("CREATE TABLE epftet (serepftet int primary key, tenant_id text, sercpttie int, facdat date,\n"
            "  locnetmnt numeric, epfintsta text);\n")
    o.write("CREATE TABLE epfdet (serepfdet int primary key, serepftet int, sercbu int, serart int,\n"
            "  sernat text, sercfr text, sercpt text, locbruliq numeric, budexe int);\n")
    o.write("CREATE TABLE epctet (serepctet int primary key, tenant_id text, sercpttie int, epcdat date,\n"
            "  epcintsta text);\n")
    o.write("CREATE TABLE epcdet (serepcdet int primary key, serepctet int, sercbu int, serart int,\n"
            "  sernat text, locbrumnt numeric);\n")
    o.write("CREATE TABLE epf_epc_link (serepfdet int, serepcdet int);\n")
    cols = ",\n  ".join(f"mnt{n:02d} numeric" for n in range(1, 21))
    # pernum/mnttyp mirror real INAMI: the allocation is re-posted quarterly (pernum 3,6,9,12);
    # PERNUM=12 is the year-end snapshot. Summing all periods overcounts (the real 785B bug).
    o.write("CREATE TABLE budget (sercle text, tenant_id text, budexe int, pernum int, mnttyp int,\n"
            "  ptrcle1 int, ptrcle2 int, ptrcle3 text, ptrcle4 text,\n  " + cols + ");\n\n")

def emit_tiers(o):
    for sup, name in SUPPLIERS.items():
        o.write(f"INSERT INTO tiecod VALUES ({SERTIE(sup)},{q(name)},{q('')});\n")
        o.write(f"INSERT INTO tiecpb VALUES ({SCPTTIE(sup)},{SERTIE(sup)});\n")
    o.write("\n")

def emit_budget(o):
    # Mirror real INAMI: rows exist for all 12 pernum; the annual allocation is re-posted at
    # each quarter (3,6,9,12) and 0 in between. PERNUM=12 is the year-end value. The budget
    # SELECT MUST filter pernum=12 — summing all periods gives 4x (the 785-billion bug in small).
    QUARTERS = {3, 6, 9, 12}
    for y in list(HIST_YEARS) + [2026]:
        for (centre, article), amt in BUDGET.items():
            # split the allocation across the 4 engagement buckets, exact sum (no correction:
            # PERNUM=12 net = exactly `amt`, so expected allocations stay round)
            m2 = round(amt * 0.4); m4 = round(amt * 0.3); m5 = round(amt * 0.2); m6 = amt - (m2 + m4 + m5)
            sercle = f"{centre}-{article}-{y}"
            for pernum in range(1, 13):
                snap = pernum in QUARTERS
                mnt = {n: 0 for n in range(1, 21)}
                if snap:
                    mnt[2], mnt[4], mnt[5], mnt[6] = m2, m4, m5, m6
                    mnt[3] = amt                 # ordonnancement ceiling (exists, we DON'T sum it here)
                    mnt[13] = round(amt * 0.7)   # their engagé  -> we IGNORE (we derive from our docs)
                    mnt[15] = round(amt * 0.5)   # their liquidé -> we IGNORE
                vals = [q(sercle), q(TENANT), y, pernum, 3, centre, article, q("00"), q("00")] \
                    + [mnt[n] for n in range(1, 21)]
                o.write("INSERT INTO budget VALUES (" + ",".join(str(v) for v in vals) + ");\n")
    o.write("\n")

def emit_factures(o, rows):
    # headers first (one row per distinct serepftet actually used), then lines
    seen_headers = {}
    for r in rows:
        if r["ref"].startswith(("FAC-NOISE",)):  # noise lines still ride a header
            pass
        h = header_of(r)
        # header carries the "primary" facture's supplier/date/status; combined line inherits header date
        if h not in seen_headers:
            seen_headers[h] = r
    for h, r in seen_headers.items():
        o.write(f"INSERT INTO epftet VALUES ({h},{q(TENANT)},{SCPTTIE(r['supplier'])},{q(r['d'])},"
                f"{r['amount']},{q(FAC_STA[r['status']])});\n")
    for r in rows:
        sernat = f"NAT{ARTICLE_FAMILY.get(r['article'], 0)}"
        o.write(f"INSERT INTO epfdet VALUES ({L(r['fid'])},{header_of(r)},{r['centre']},{r['article']},"
                f"{q(sernat)},{q('CFR'+str(r['supplier']))},{q('CPT'+str(r['centre']))},"
                f"{r['amount']},{r['d'].year});\n")

def emit_commandes(o, rows):
    for r in rows:
        o.write(f"INSERT INTO epctet VALUES ({CH(r['cid'])},{q(TENANT)},{SCPTTIE(r['supplier'])},"
                f"{q(r['d'])},{q(CMD_STA[r['status']])});\n")
    for r in rows:
        sernat = f"NAT{ARTICLE_FAMILY.get(r['article'], 0)}"
        o.write(f"INSERT INTO epcdet VALUES ({CL(r['cid'])},{CH(r['cid'])},{r['centre']},{r['article']},"
                f"{q(sernat)},{r['amount']});\n")

def emit_links(o, frows):
    # base 1:1 links (facture line -> its commande line)
    for r in frows:
        if r.get("commande_id"):
            o.write(f"INSERT INTO epf_epc_link VALUES ({L(r['fid'])},{CL(r['commande_id'])});\n")
    # ── real MANY-TO-MANY proof ──
    # pick two consecutive Electricite facture lines that each already have their own order,
    # then cross-link so: one invoice line -> 2 orders, and one order -> 2 invoice lines.
    elec = [r for r in frows if r["centre"]==20 and r["article"]==200 and r.get("commande_id")]
    if len(elec) >= 2:
        a, b = elec[0], elec[1]
        o.write(f"-- M:N: invoice line {L(a['fid'])} settles a 2nd order too\n")
        o.write(f"INSERT INTO epf_epc_link VALUES ({L(a['fid'])},{CL(b['commande_id'])});\n")
        o.write(f"-- M:N: order {CL(a['commande_id'])} is invoiced by a 2nd invoice line too\n")
        o.write(f"INSERT INTO epf_epc_link VALUES ({L(b['fid'])},{CL(a['commande_id'])});\n")
    o.write("\n")

here = os.path.dirname(os.path.abspath(__file__))
with open(os.path.join(here, "gti_source.sql"), "w", encoding="utf-8", newline="\n") as o:
    o.write("-- INAMI-SHAPED GroundTruth: schema + tiers + budget + 2021..2025 history.\n")
    o.write("-- Usage: createdb gt_inami_source && psql -d gt_inami_source -f gti_source.sql\n\n")
    emit_schema(o)
    o.write("-- suppliers (name via tiecpb -> tiecod)\n"); emit_tiers(o)
    o.write("-- budget (PTRCLE1=centre PTRCLE2=article ; allocation = MNT02+MNT04+MNT05+MNT06)\n"); emit_budget(o)
    o.write("-- factures history (epftet header + epfdet lines ; pointer on the LINE)\n"); emit_factures(o, fac_rows)
    o.write("\n-- commandes history (epctet header + epcdet lines)\n"); emit_commandes(o, cmd_rows)
    o.write("\n-- invoice-line <-> order-line links (with real many-to-many)\n"); emit_links(o, fac_rows)

with open(os.path.join(here, "gti_2026_anomalies.sql"), "w", encoding="utf-8", newline="\n") as o:
    o.write("-- INAMI-SHAPED GroundTruth 2026 live rows. Load AFTER the initial import built the series,\n")
    o.write("-- then run an incremental import so each line is scored against its series.\n\n")
    o.write("-- factures (2026)\n")
    rows = [r for r, _ in anom_fac]
    for r, note in anom_fac:
        o.write(f"-- {note}\n")
    emit_factures(o, rows)
    o.write("\n-- commandes (2026)\n")
    crows = [r for r, _ in anom_cmd]
    emit_commandes(o, crows)
    o.write("\n-- 2026 links\n");
    for r in rows:
        if r.get("commande_id"):
            o.write(f"INSERT INTO epf_epc_link VALUES ({L(r['fid'])},{CL(r['commande_id'])});\n")

# ── expected stats (line-grain series, identical to ../GroundTruth) ──
import math
def mean(xs): return sum(xs)/len(xs) if xs else 0.0
def std(xs):
    if len(xs) < 2: return 0.0
    m = mean(xs); return math.sqrt(sum((x-m)**2 for x in xs)/(len(xs)-1))
def collect(centre, article):
    return [(r['amount'], r['d']) for r in fac_rows
            if r['centre']==centre and r['article']==article and r['status']!='ANNULE'
            and not r['ref'].startswith('FAC-NOISE')]
print("EXPECTED FACTURE SERIES (grouped by sercbu|serart), history only:")
for (c,a,nm) in [(10,100,"10/100 Loyer"),(20,200,"20/200 Electricite"),(10,300,"10/300 Fourn"),
                 (30,300,"30/300 Fourn"),(30,400,"30/400 Maint"),(40,500,"40/500 Conseil")]:
    xs = collect(c,a); amts=[x for x,_ in xs]
    print(f"  {nm:22s} n={len(amts):3d} mu={mean(amts):8.1f} sigma={std(amts):7.1f} cv={(std(amts)/mean(amts) if amts else 0):.3f}")
print(f"\nHistory: facture lines={len(fac_rows)} commande lines={len(cmd_rows)} budget rows={6*6}")
print(f"2026: facture lines={len(anom_fac)} commande lines={len(anom_cmd)}")
print(f"Multi-line-header proof: serepftet {H(combo_a['fid'])} carries lines "
      f"{L(combo_a['fid'])} (10/100) + {L(combo_b['fid'])} (10/300)")
print("Budget alloc check (2025):", {f"{c}/{a}": v for (c,a),v in BUDGET.items()})
