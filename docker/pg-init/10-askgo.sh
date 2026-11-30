#!/bin/bash
# Runs once on first Postgres init (empty volume). Creates the askgo SOURCE database and loads the
# 3-client dump, alongside the app's anomaly_db (created by POSTGRES_DB). The askgo connector points
# at jdbc:postgresql://db:5432/askgo.
set -e
psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -c "CREATE DATABASE askgo;"
if [ -f /askgo/askgo_pgadmin.sql ]; then
  psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d askgo -f /askgo/askgo_pgadmin.sql
  echo "askgo source DB loaded."
else
  echo "WARN: /askgo/askgo_pgadmin.sql not found — askgo source DB is empty (run build_askgo.py)."
fi
