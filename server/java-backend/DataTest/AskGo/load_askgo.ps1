# ============================================================================
#  askgo — one-command loader for the unified multi-tenant ERP source DB.
#  Creates the `askgo` database and loads the 3 clients (INAMI + Ordi + KCE)
#  into shared INAMI-shaped tables, separated by tenant_id.
#
#  Usage (PowerShell, from this folder):
#     ./load_askgo.ps1                 # (re)build CSVs + create DB + load
#     ./load_askgo.ps1 -SkipBuild      # DB only, reuse existing data/*.csv
#
#  After it finishes:
#     1. In the app: import  askgo_connector.json  (assistant / integrations)
#     2. Exécuter each pipeline (roles pre-filled), Save
#     3. Create/link 3 platform tenants for external ids inami / ordi / kce
#     4. Deploy -> initial import builds the series + budget per tenant
# ============================================================================
param([switch]$SkipBuild)

# Continue (not Stop): psql prints NOTICE lines on stderr, which PowerShell would
# otherwise treat as a terminating error. The sanity-check query at the end is the
# real success signal.
$ErrorActionPreference = "Continue"
$PSQL = "C:\Program Files\PostgreSQL\16\bin\psql.exe"
$DB   = "askgo"
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$env:PGPASSWORD       = "@Heisbytheriver123"
$env:PGCLIENTENCODING = "UTF8"
Set-Location $here

if (-not $SkipBuild) {
    Write-Host "Building unified CSVs (data/askgo_*.csv) ..." -ForegroundColor Cyan
    python build_askgo.py
}

Write-Host "Creating fresh database $DB ..." -ForegroundColor Cyan
& $PSQL -U postgres -c "DROP DATABASE IF EXISTS $DB;" | Out-Null
& $PSQL -U postgres -c "CREATE DATABASE $DB;"         | Out-Null

Write-Host "Loading schema + data (askgo_schema.sql) ..." -ForegroundColor Cyan
& $PSQL -U postgres -d $DB -q -f "askgo_schema.sql"

Write-Host ""
Write-Host "=== Row counts per tenant (leak check) ===" -ForegroundColor Green
& $PSQL -U postgres -d $DB -c @"
select tenant_id,
       (select count(*) from epftet e where e.tenant_id=t.tenant_id) as inv_hdr,
       (select count(*) from epfdet d where d.tenant_id=t.tenant_id) as inv_line,
       (select count(*) from tiers  s where s.tenant_id=t.tenant_id) as suppliers,
       (select count(*) from budget b where b.tenant_id=t.tenant_id) as budget_rows,
       (select count(*) from epcdet o where o.tenant_id=t.tenant_id) as order_line
from (select distinct tenant_id from epftet) t order by tenant_id;
"@
Write-Host ""
Write-Host "NEXT: import askgo_connector.json in the app; link tenants inami/ordi/kce; deploy." -ForegroundColor Yellow
