#!/usr/bin/env python3
"""
Deterministic CSV test-data generator for the AnomalyIQ FACTURE pipeline.

Produces:
    data/suppliers.csv   (~10 rows)
    data/factures.csv    (fact table, ~650+ rows)

Planted anomalies (4):
    1. AMOUNT   — (SUP004, CC-SOUTH) in 2024-03: ~5x the series mean
    2. DUPLICATE — copy of (SUP006, CC-NORTH) 2023-06 facture, new invoice_id
    3. MISSING  — (SUP009, CC-EAST) stops after 2024-08 (gap Sep–Dec 2024)
    4. VOLUME   — (SUP002, CC-EAST) has 6 factures in 2024-05 instead of 1

Requirements: Python 3.8+, stdlib only (csv, random, datetime, os, pathlib).
Re-running produces byte-identical output (fixed seed 42).
"""

import csv
import random
import os
from datetime import date
from pathlib import Path

# ──────────────────────────────────────────────────────────────────────
# Constants
# ──────────────────────────────────────────────────────────────────────
SEED = 42
random.seed(SEED)

SCRIPT_DIR = Path(__file__).resolve().parent
DATA_DIR = SCRIPT_DIR / "data"

START_YEAR, START_MONTH = 2022, 1
END_YEAR, END_MONTH = 2024, 12
PROVISIONAL_CUTOFF = date(2024, 11, 1)  # months >= this are provisional

# ──────────────────────────────────────────────────────────────────────
# Suppliers
# ──────────────────────────────────────────────────────────────────────
SUPPLIERS = [
    ("SUP001", "North IT Services",      "IT"),
    ("SUP002", "Eastern Tech Solutions",  "IT"),
    ("SUP003", "Central IT Partners",     "IT"),
    ("SUP004", "Summit Consulting Group", "CONSULTING"),
    ("SUP005", "Apex Advisory Ltd",       "CONSULTING"),
    ("SUP006", "CleanCo Facilities",      "FACILITIES"),
    ("SUP007", "BrightSpace Maintenance", "FACILITIES"),
    ("SUP008", "SafeGuard Property Svcs", "FACILITIES"),
    ("SUP009", "CityPower Utilities",     "UTILITIES"),
    ("SUP010", "AquaFlow Water Co",       "UTILITIES"),
]

# ──────────────────────────────────────────────────────────────────────
# Active recurring series: (supplier_code, cost_center, mean_amount)
# 18 series, each emitting 1 facture/month normally
# ──────────────────────────────────────────────────────────────────────
SERIES = [
    # IT suppliers (mean ~7500–9000)
    ("SUP001", "CC-NORTH",  8000),
    ("SUP001", "CC-SOUTH",  7500),
    ("SUP002", "CC-EAST",   8500),
    ("SUP002", "CC-WEST",   9000),
    ("SUP003", "CC-NORTH",  7800),
    # CONSULTING suppliers (mean ~13500–16000)
    ("SUP004", "CC-SOUTH", 15000),
    ("SUP004", "CC-WEST",  14000),
    ("SUP005", "CC-NORTH", 16000),
    ("SUP005", "CC-EAST",  13500),
    # FACILITIES suppliers (mean ~2800–3200)
    ("SUP006", "CC-NORTH",  3000),
    ("SUP006", "CC-SOUTH",  3200),
    ("SUP007", "CC-WEST",   2800),
    ("SUP007", "CC-EAST",   3100),
    ("SUP008", "CC-NORTH",  2900),
    # UTILITIES suppliers (mean ~1100–1300)
    ("SUP009", "CC-SOUTH",  1200),
    ("SUP009", "CC-EAST",   1100),
    ("SUP010", "CC-WEST",   1300),
    ("SUP010", "CC-NORTH",  1150),
]

# ──────────────────────────────────────────────────────────────────────
# Anomaly definitions
# ──────────────────────────────────────────────────────────────────────
# 1. AMOUNT spike
AMOUNT_ANOMALY = {
    "supplier_code": "SUP004",
    "cost_center": "CC-SOUTH",
    "year": 2024, "month": 3,
    "multiplier": 5.0,
}

# 2. DUPLICATE
DUPLICATE_ANOMALY = {
    "supplier_code": "SUP006",
    "cost_center": "CC-NORTH",
    "year": 2023, "month": 6,
}

# 3. MISSING — series stops after 2024-08
MISSING_ANOMALY = {
    "supplier_code": "SUP009",
    "cost_center": "CC-EAST",
    "last_year": 2024, "last_month": 8,
}

# 4. VOLUME burst — 6 factures in one month
VOLUME_ANOMALY = {
    "supplier_code": "SUP002",
    "cost_center": "CC-EAST",
    "year": 2024, "month": 5,
    "extra_count": 5,  # 5 extra + 1 normal = 6 total
}


# ──────────────────────────────────────────────────────────────────────
# Helpers
# ──────────────────────────────────────────────────────────────────────
def month_range(start_y, start_m, end_y, end_m):
    """Yield (year, month) tuples from start to end inclusive."""
    y, m = start_y, start_m
    while (y, m) <= (end_y, end_m):
        yield y, m
        m += 1
        if m > 12:
            m = 1
            y += 1


def noisy_amount(mean, noise_pct=0.12):
    """Return amount with uniform noise of ±noise_pct around mean, 2 dp."""
    factor = 1.0 + random.uniform(-noise_pct, noise_pct)
    return round(mean * factor, 2)


def pick_status(invoice_date):
    """Provisional for recent months, final for older."""
    if invoice_date >= PROVISIONAL_CUTOFF:
        return random.choice(["DRAFT", "PENDING"])
    else:
        return random.choice(["PAID", "VALIDATED"])


# ──────────────────────────────────────────────────────────────────────
# Main generation
# ──────────────────────────────────────────────────────────────────────
def generate():
    os.makedirs(DATA_DIR, exist_ok=True)
    invoice_counter = 0
    factures = []

    # Track the duplicate target for anomaly #2
    duplicate_source_row = None

    for supplier_code, cost_center, mean_amt in SERIES:
        is_missing_series = (
            supplier_code == MISSING_ANOMALY["supplier_code"]
            and cost_center == MISSING_ANOMALY["cost_center"]
        )

        for year, month in month_range(START_YEAR, START_MONTH, END_YEAR, END_MONTH):
            # Anomaly 3: MISSING — skip months after cutoff for this series
            if is_missing_series:
                if (year, month) > (MISSING_ANOMALY["last_year"], MISSING_ANOMALY["last_month"]):
                    continue

            invoice_date = date(year, month, 15)  # mid-month
            amount = noisy_amount(mean_amt)

            # Anomaly 1: AMOUNT spike
            if (supplier_code == AMOUNT_ANOMALY["supplier_code"]
                    and cost_center == AMOUNT_ANOMALY["cost_center"]
                    and year == AMOUNT_ANOMALY["year"]
                    and month == AMOUNT_ANOMALY["month"]):
                amount = round(mean_amt * AMOUNT_ANOMALY["multiplier"]
                               * (1.0 + random.uniform(-0.05, 0.05)), 2)

            invoice_counter += 1
            invoice_id = f"INV-{invoice_counter:06d}"
            status = pick_status(invoice_date)

            row = {
                "invoice_id": invoice_id,
                "supplier_code": supplier_code,
                "cost_center": cost_center,
                "invoice_date": invoice_date.isoformat(),
                "amount": f"{amount:.2f}",
                "status": status,
            }
            factures.append(row)

            # Anomaly 2: DUPLICATE — remember the source row
            if (supplier_code == DUPLICATE_ANOMALY["supplier_code"]
                    and cost_center == DUPLICATE_ANOMALY["cost_center"]
                    and year == DUPLICATE_ANOMALY["year"]
                    and month == DUPLICATE_ANOMALY["month"]):
                duplicate_source_row = dict(row)

            # Anomaly 4: VOLUME burst — add extra factures
            if (supplier_code == VOLUME_ANOMALY["supplier_code"]
                    and cost_center == VOLUME_ANOMALY["cost_center"]
                    and year == VOLUME_ANOMALY["year"]
                    and month == VOLUME_ANOMALY["month"]):
                for _ in range(VOLUME_ANOMALY["extra_count"]):
                    invoice_counter += 1
                    extra_id = f"INV-{invoice_counter:06d}"
                    extra_amount = noisy_amount(mean_amt)
                    factures.append({
                        "invoice_id": extra_id,
                        "supplier_code": supplier_code,
                        "cost_center": cost_center,
                        "invoice_date": invoice_date.isoformat(),
                        "amount": f"{extra_amount:.2f}",
                        "status": status,
                    })

    # Insert the duplicate row (anomaly #2) at the end with a new invoice_id
    if duplicate_source_row:
        invoice_counter += 1
        duplicate_source_row["invoice_id"] = f"INV-{invoice_counter:06d}"
        factures.append(duplicate_source_row)

    # ── Write suppliers.csv ──────────────────────────────────────────
    suppliers_path = DATA_DIR / "suppliers.csv"
    with open(suppliers_path, "w", newline="", encoding="utf-8") as f:
        writer = csv.DictWriter(f, fieldnames=["supplier_code", "supplier_name", "category"])
        writer.writeheader()
        for code, name, cat in SUPPLIERS:
            writer.writerow({"supplier_code": code, "supplier_name": name, "category": cat})
    print(f"Wrote {len(SUPPLIERS)} rows -> {suppliers_path}")

    # ── Write factures.csv ───────────────────────────────────────────
    factures_path = DATA_DIR / "factures.csv"
    fieldnames = ["invoice_id", "supplier_code", "cost_center",
                  "invoice_date", "amount", "status"]
    with open(factures_path, "w", newline="", encoding="utf-8") as f:
        writer = csv.DictWriter(f, fieldnames=fieldnames)
        writer.writeheader()
        for row in factures:
            writer.writerow(row)
    print(f"Wrote {len(factures)} rows -> {factures_path}")

    # ── Summary ──────────────────────────────────────────────────────
    print(f"\n=== Summary ===")
    print(f"Suppliers:  {len(SUPPLIERS)} rows")
    print(f"Factures:   {len(factures)} rows")
    print(f"Series:     {len(SERIES)} active recurring groups")
    print(f"Date range: {START_YEAR}-{START_MONTH:02d} to {END_YEAR}-{END_MONTH:02d} "
          f"({sum(1 for _ in month_range(START_YEAR, START_MONTH, END_YEAR, END_MONTH))} months)")
    print(f"\nPlanted anomalies:")
    print(f"  1. AMOUNT  — ({AMOUNT_ANOMALY['supplier_code']}, "
          f"{AMOUNT_ANOMALY['cost_center']}) {AMOUNT_ANOMALY['year']}-{AMOUNT_ANOMALY['month']:02d}")
    print(f"  2. DUPLICATE — ({DUPLICATE_ANOMALY['supplier_code']}, "
          f"{DUPLICATE_ANOMALY['cost_center']}) {DUPLICATE_ANOMALY['year']}-{DUPLICATE_ANOMALY['month']:02d}")
    print(f"  3. MISSING — ({MISSING_ANOMALY['supplier_code']}, "
          f"{MISSING_ANOMALY['cost_center']}) gap after "
          f"{MISSING_ANOMALY['last_year']}-{MISSING_ANOMALY['last_month']:02d}")
    print(f"  4. VOLUME  — ({VOLUME_ANOMALY['supplier_code']}, "
          f"{VOLUME_ANOMALY['cost_center']}) {VOLUME_ANOMALY['year']}-{VOLUME_ANOMALY['month']:02d}")


if __name__ == "__main__":
    generate()
