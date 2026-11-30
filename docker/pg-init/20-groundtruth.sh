#!/bin/bash
# Runs once on first Postgres init (empty volume). Creates the GroundTruth SOURCE database
# (gt_source) and loads its base history, next to anomaly_db and askgo. The GroundTruth connector
# points at jdbc:postgresql://db:5432/gt_source.
#
# Only the base history (gt_source.sql) is loaded here. The planted 2026 anomalies
# (gt_2026_anomalies.sql) must be loaded AFTER the first import has built the series — see
# server/java-backend/DataTest/README.md.
set -e
psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -c "CREATE DATABASE gt_source;"
if [ -f /seed/groundtruth/gt_source.sql ]; then
  psql -v ON_ERROR_STOP=1 -q -U "$POSTGRES_USER" -d gt_source -f /seed/groundtruth/gt_source.sql
  echo "gt_source (GroundTruth) source DB loaded."
else
  echo "WARN: /seed/groundtruth/gt_source.sql not found — gt_source DB is empty."
fi
