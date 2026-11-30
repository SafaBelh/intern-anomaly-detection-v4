#!/usr/bin/env python3
# Regenerate the Oracle askgo DB init from the CSVs in ../data (produced by build_askgo.py /
# load_askgo.ps1). Emits 01_schema.sql + chunked 02_data_NNN.sql (batched INSERT ALL), all
# gitignored except 01_schema.sql. The gvenzl/oracle-free container auto-runs them (alphabetically)
# on first boot.
#   cd server/java-backend/DataTest/AskGo/oracle && python csv_to_oracle.py
#
# Two things that matter for Oracle:
#  1. Each file starts by CONNECT-ing as the app user (askgo@FREEPDB1) — gvenzl runs init scripts as
#     SYS in CDB$ROOT otherwise, so the tables would land in the wrong container.
#  2. The data is split into ~15k-row chunks: a single 72MB file crashes sqlplus at init.
import csv, glob, os

HERE = os.path.dirname(os.path.abspath(__file__))
DATA = os.path.join(HERE, "..", "data")
CONNECT = "connect askgo/askgo@//localhost:1521/FREEPDB1\n"
ROWS_PER_FILE = 15000
BATCH = 200

def q(v):
    return "NULL" if (v is None or v == "") else "'" + v.replace("'", "''") + "'"

# clean old data chunks
for old in glob.glob(os.path.join(HERE, "02_data_*.sql")):
    os.remove(old)

schema = open(os.path.join(HERE, "01_schema.sql"), "w", encoding="utf-8")
schema.write(CONNECT)

chunk_idx = 0
def new_chunk():
    global chunk_idx, data, rows_in_file
    chunk_idx += 1
    data = open(os.path.join(HERE, f"02_data_{chunk_idx:03d}.sql"), "w", encoding="utf-8")
    data.write(CONNECT)
    rows_in_file = 0
    return data
data = new_chunk()

for path in sorted(glob.glob(os.path.join(DATA, "askgo_*.csv"))):
    t = os.path.basename(path)[len("askgo_"):-4]
    with open(path, newline="", encoding="utf-8") as f:
        r = csv.reader(f); cols = next(r)
        schema.write(f"BEGIN EXECUTE IMMEDIATE 'DROP TABLE {t} CASCADE CONSTRAINTS'; EXCEPTION WHEN OTHERS THEN NULL; END;\n/\n")
        schema.write("CREATE TABLE %s (\n  %s\n);\n" % (t, ",\n  ".join(f"{c} varchar2(4000)" for c in cols)))
        collist = "(" + ",".join(cols) + ")"
        batch = []
        def flush():
            global rows_in_file, data
            if not batch:
                return
            data.write("INSERT ALL\n")
            for row in batch:
                data.write(f"  INTO {t} {collist} VALUES ({','.join(q(x) for x in row)})\n")
            data.write("SELECT * FROM dual;\n")
            rows_in_file += len(batch); batch.clear()
            if rows_in_file >= ROWS_PER_FILE:
                data.write("COMMIT;\n"); data.close(); data = new_chunk()
        for row in r:
            row = (row + [None] * len(cols))[:len(cols)]
            batch.append(row)
            if len(batch) >= BATCH:
                flush()
        flush()
schema.write("COMMIT;\n"); schema.close()
data.write("COMMIT;\n"); data.close()
print(f"Wrote 01_schema.sql + {chunk_idx} data chunk(s)")
