#!/usr/bin/env python3
# ============================================================================
#  build_askgo.py  —  unify the 3 real client datasets into ONE ERP DB (askgo)
#
#  InamiData / OrdiData / KceData all share the CIVITAS/Anael (INAMI) shape:
#     epftet (invoice header) + epfdet (invoice line) + tiers + budget
#     (+ epctet / epcdet orders, INAMI only).
#  Their column ORDER and column SET differ per export, so we map by column
#  NAME into one fixed unified schema and prepend a tenant_id that separates
#  the three clients (inami / ordi / kce) — this is what prevents any data leak
#  once they live in the same tables.
#
#  Output:
#    ./data/askgo_*.csv  (one normalized CSV per unified table, all tenants
#                         appended; loaded by askgo_schema.sql via \copy)
#    ./askgo_pgadmin.sql (the same schema + data as self-contained SQL)
#
#  Reproducible: edit + re-run to regenerate.  No DB access here (pure files).
# ============================================================================
import csv, glob, os, sys, io

csv.field_size_limit(10_000_000)
sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding="utf-8")

HERE = os.path.dirname(os.path.abspath(__file__))
DATATEST = os.path.abspath(os.path.join(HERE, ".."))
OUT = os.path.join(HERE, "data")
SCHEMA = os.path.join(HERE, "askgo_schema.sql")
PGADMIN_SQL = os.path.join(HERE, "askgo_pgadmin.sql")
INSERT_BATCH_SIZE = 1000
os.makedirs(OUT, exist_ok=True)

# tenant -> source folder
TENANT_FOLDER = {"inami": "InamiData", "ordi": "OrdiData", "kce": "KceData"}

# unified table -> (list of output columns after tenant_id, filename needles to locate the source CSV)
# output column order is FIXED (matches askgo_schema.sql).  tenant_id is prepended by the writer.
TABLES = {
    "epftet": (["serepftet", "sercpttie", "facdat", "epfintsta", "locnetmnt"], ["epftet"]),
    "epfdet": (["serepfdet", "serepftet", "sercbu", "serart", "sernat", "locbruliq", "budexe"], ["epfdet"]),
    "tiers":  (["sercpttie", "tienom1", "sertie", "tiecod"], ["tiers"]),
    "budget": (["ptrcle1", "ptrcle2", "budexe", "pernum", "mnttyp"]
               + [f"mnt{i:02d}" for i in range(1, 21)], ["budget"]),
    # orders: INAMI only
    "epctet": (["serepctet", "epcdat", "epcintsta", "sercpttie"], ["epctet"]),
    "epcdet": (["serepcdet", "serepctet", "sercbu", "serart", "sernat", "locbrumnt"], ["epcdet"]),
}


def find_csv(folder, needles):
    for p in glob.glob(os.path.join(DATATEST, folder, "*.csv")):
        b = os.path.basename(p).lower()
        if all(n in b for n in needles):
            return p
    return None


def copy_table(table, out_cols, needles):
    out_path = os.path.join(OUT, f"askgo_{table}.csv")
    total = 0
    per_tenant = {}
    with open(out_path, "w", encoding="utf-8", newline="") as fout:
        w = csv.writer(fout)
        w.writerow(["tenant_id"] + out_cols)
        for tenant, folder in TENANT_FOLDER.items():
            src = find_csv(folder, needles)
            if not src:
                per_tenant[tenant] = 0
                continue
            n = 0
            with open(src, encoding="utf-8-sig", newline="") as fin:
                r = csv.reader(fin)
                header = [h.strip().upper() for h in next(r)]
                idx = {c: header.index(c.upper()) if c.upper() in header else None for c in out_cols}
                for row in r:
                    vals = []
                    for c in out_cols:
                        i = idx[c]
                        vals.append(row[i].strip() if (i is not None and i < len(row)) else "")
                    w.writerow([tenant] + vals)
                    n += 1
            per_tenant[tenant] = n
            total += n
    print(f"  {table:8s} -> askgo_{table}.csv  total={total:>7d}  " +
          "  ".join(f"{t}={c}" for t, c in per_tenant.items()))
    return total


def read_schema_sections():
    r"""Reuse the authoritative DDL/indexes while omitting psql-only \copy lines."""
    with open(SCHEMA, encoding="utf-8") as fin:
        lines = fin.read().splitlines()

    try:
        ddl_start = next(i for i, line in enumerate(lines)
                         if line.startswith("DROP TABLE IF EXISTS"))
        copy_start = next(i for i, line in enumerate(lines)
                          if line.startswith("\\copy "))
        indexes_start = next(i for i, line in enumerate(lines[copy_start:], copy_start)
                             if line.startswith("-- Tenant-scoped join/lookup indexes."))
    except StopIteration as exc:
        raise RuntimeError(
            "Could not locate DDL, \\copy, or index sections in askgo_schema.sql"
        ) from exc

    ddl = "\n".join(lines[ddl_start:copy_start]).rstrip()
    indexes = "\n".join(lines[indexes_start:]).rstrip()
    return ddl, indexes


def sql_value(value):
    """Match PostgreSQL CSV COPY semantics: empty unquoted fields are NULL."""
    if value == "":
        return "NULL"
    return "'" + value.replace("'", "''") + "'"


def write_insert(fout, table, columns, rows):
    fout.write(f"INSERT INTO {table} ({', '.join(columns)}) VALUES\n")
    fout.write(",\n".join(rows))
    fout.write(";\n\n")


def build_pgadmin_sql(expected_counts):
    ddl, indexes = read_schema_sections()
    inserted_counts = {}

    with open(PGADMIN_SQL, "w", encoding="utf-8", newline="\n") as fout:
        fout.write("""-- ============================================================================
--  askgo — unified multi-tenant ERP source DB (INAMI + Ordi + KCE)
--
--  In pgAdmin: create an empty database `askgo`, connect to it, open Query Tool, open this file, Run.
--
--  Generated by build_askgo.py from the same normalized data used by the CSV
--  loader. Do not edit this generated file by hand.
-- ============================================================================

BEGIN;
SET LOCAL standard_conforming_strings = on;

""")
        fout.write(ddl)
        fout.write("\n\n")

        for table, (out_cols, _) in TABLES.items():
            columns = ["tenant_id"] + out_cols
            csv_path = os.path.join(OUT, f"askgo_{table}.csv")
            count = 0
            batch = []

            with open(csv_path, encoding="utf-8", newline="") as fin:
                reader = csv.reader(fin)
                header = next(reader)
                if header != columns:
                    raise RuntimeError(
                        f"Unexpected columns in {csv_path}: {header!r} != {columns!r}"
                    )

                for row_number, row in enumerate(reader, start=2):
                    if len(row) != len(columns):
                        raise RuntimeError(
                            f"Unexpected field count in {csv_path}:{row_number}: "
                            f"{len(row)} != {len(columns)}"
                        )
                    batch.append("(" + ", ".join(sql_value(value) for value in row) + ")")
                    count += 1
                    if len(batch) == INSERT_BATCH_SIZE:
                        write_insert(fout, table, columns, batch)
                        batch.clear()

            if batch:
                write_insert(fout, table, columns, batch)

            if count != expected_counts[table]:
                raise RuntimeError(
                    f"SQL row count for {table} ({count}) does not match CSV ({expected_counts[table]})"
                )
            inserted_counts[table] = count

        fout.write(indexes)
        fout.write("\n\nCOMMIT;\n")

    size_mb = os.path.getsize(PGADMIN_SQL) / (1024 * 1024)
    print(f"  pgAdmin -> {os.path.basename(PGADMIN_SQL)}  "
          f"rows={sum(inserted_counts.values())}  size={size_mb:.1f} MiB")
    return inserted_counts


def main():
    print("Building unified askgo/*.csv from InamiData + OrdiData + KceData ...")
    counts = {}
    for table, (cols, needles) in TABLES.items():
        counts[table] = copy_table(table, cols, needles)
    build_pgadmin_sql(counts)
    print(f"Done. {sum(counts.values())} rows written across {len(TABLES)} tables")


if __name__ == "__main__":
    main()
