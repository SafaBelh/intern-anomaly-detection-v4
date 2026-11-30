# ============================================================================
#  GroundTruth (askgo / INAMI-shaped) — one-command DB loader
#  Creates the source DB and loads the HISTORY (2021-2025).
#  Same structure as INAMI: epftet/epfdet + epctet/epcdet + tiers + budget(PTRCLE+MNTxx).
#
#  Usage (PowerShell, from this folder):
#     ./load_groundtruth.ps1
#
#  After it finishes:
#     1. In the app, import  gti_connector.json  (assistant / integrations)
#     2. Press Exécuter on each pipeline, Save, create tenant for external id 'inamigt', Deploy
#        -> initial import builds the series + budget
#     3. Then run:  ./load_groundtruth.ps1 -Anomalies    (loads the 2026 live rows)
#        and run an incremental import -> the planted anomalies get scored.
# ============================================================================
param([switch]$Anomalies)

$ErrorActionPreference = "Stop"
$PSQL = "C:\Program Files\PostgreSQL\16\bin\psql.exe"
$DB   = "gt_inami_source"
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$env:PGPASSWORD     = "@Heisbytheriver123"
$env:PGCLIENTENCODING = "UTF8"

if ($Anomalies) {
    Write-Host "Loading 2026 live rows (planted anomalies) into $DB ..." -ForegroundColor Cyan
    & $PSQL -U postgres -d $DB -q -f "$here\gti_2026_anomalies.sql"
    Write-Host "Done. Now run an INCREMENTAL import in the app so the 2026 rows are scored." -ForegroundColor Green
    return
}

Write-Host "Creating fresh database $DB ..." -ForegroundColor Cyan
& $PSQL -U postgres -c "DROP DATABASE IF EXISTS $DB;"    | Out-Null
& $PSQL -U postgres -c "CREATE DATABASE $DB;"            | Out-Null

Write-Host "Loading schema + history (gti_source.sql) ..." -ForegroundColor Cyan
& $PSQL -U postgres -d $DB -q -f "$here\gti_source.sql"

Write-Host ""
Write-Host "=== Loaded. Sanity check: ===" -ForegroundColor Green
& $PSQL -U postgres -d $DB -c @"
select 'factures lines' as t, count(*) from epfdet
union all select 'commande lines', count(*) from epcdet
union all select 'invoice<->order links', count(*) from epf_epc_link
union all select 'budget rows (all periods)', count(*) from budget
union all select 'budget rows (pernum=12)', count(*) from budget where pernum=12;
"@
Write-Host ""
Write-Host "Budget allocation per pointer (2025, senior formula MNT02+04+05+06):" -ForegroundColor Green
& $PSQL -U postgres -d $DB -c @"
select ptrcle1 as centre, ptrcle2 as article, (mnt02+mnt04+mnt05+mnt06) as alloue
from budget where budexe=2025 and pernum=12 order by 1,2;
"@
Write-Host ""
Write-Host "NEXT: import gti_connector.json in the app, deploy tenant 'inamigt', then run:  ./load_groundtruth.ps1 -Anomalies" -ForegroundColor Yellow
