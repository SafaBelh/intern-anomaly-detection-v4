-- ============================================================================
--  askgo — unified multi-tenant ERP source DB (INAMI + Ordi + KCE)
--  One set of INAMI-shaped tables; every row carries tenant_id so the three
--  clients share the tables without leaking into each other.  Every JOIN in
--  the connector adapter SQL is tenant-scoped (… AND a.tenant_id = b.tenant_id).
--
--  Run from this folder:   \copy paths are RELATIVE to psql's working dir.
--     psql -U postgres -d askgo -f askgo_schema.sql
--  (load_askgo.ps1 creates the DB first and cd's here.)
-- ============================================================================

DROP TABLE IF EXISTS epfdet, epftet, epcdet, epctet, tiers, budget CASCADE;

-- All columns TEXT: the adapter returns strings anyway; budget casts on read.
CREATE TABLE epftet (   -- invoice header
  tenant_id  text,
  serepftet  text,      -- header id
  sercpttie  text,      -- supplier account
  facdat     text,      -- invoice date (yyyy-mm-dd)
  epfintsta  text,      -- internal status (40/50 final, 90 rejected)
  locnetmnt  text       -- header net total (not monitored; line amount is)
);

CREATE TABLE epfdet (   -- invoice line  (the monitored document)
  tenant_id  text,
  serepfdet  text,      -- line id  = the document key
  serepftet  text,      -- FK -> epftet
  sercbu     text,      -- budget centre  (pointer + group dim)
  serart     text,      -- article        (pointer + group dim)
  sernat     text,      -- nature         (dim)
  locbruliq  text,      -- line amount     (the monitored euro)
  budexe     text       -- fiscal year
);

CREATE TABLE tiers (    -- suppliers
  tenant_id  text,
  sercpttie  text,      -- supplier account (join key to epftet/epctet)
  tienom1    text,      -- supplier name
  sertie     text,
  tiecod     text
);

CREATE TABLE budget (   -- budget allocations (MNTxx, PTRCLE1..4)
  tenant_id  text,
  ptrcle1    text,      -- pointer axis 1  (== sercbu value)
  ptrcle2    text,      -- pointer axis 2  (== serart value)
  budexe     text,      -- fiscal year
  pernum     text,      -- period 1..12 (12 = year-end ceiling)
  mnttyp     text,      -- amount type (3)
  -- MNT01..MNT20: which columns hold the allocation is per client:
  --   INAMI + KCE  -> MNT02+MNT04+MNT05+MNT06 ;  Ordi -> MNT12/MNT14/MNT15
  mnt01 text, mnt02 text, mnt03 text, mnt04 text, mnt05 text,
  mnt06 text, mnt07 text, mnt08 text, mnt09 text, mnt10 text,
  mnt11 text, mnt12 text, mnt13 text, mnt14 text, mnt15 text,
  mnt16 text, mnt17 text, mnt18 text, mnt19 text, mnt20 text
);

CREATE TABLE epctet (   -- order header (INAMI only)
  tenant_id  text,
  serepctet  text,
  epcdat     text,
  epcintsta  text,
  sercpttie  text
);

CREATE TABLE epcdet (   -- order line (INAMI only)
  tenant_id  text,
  serepcdet  text,
  serepctet  text,
  sercbu     text,
  serart     text,
  sernat     text,
  locbrumnt  text
);

\copy epftet FROM 'data/askgo_epftet.csv' WITH (FORMAT csv, HEADER true)
\copy epfdet FROM 'data/askgo_epfdet.csv' WITH (FORMAT csv, HEADER true)
\copy tiers  FROM 'data/askgo_tiers.csv'  WITH (FORMAT csv, HEADER true)
\copy budget FROM 'data/askgo_budget.csv' WITH (FORMAT csv, HEADER true)
\copy epctet FROM 'data/askgo_epctet.csv' WITH (FORMAT csv, HEADER true)
\copy epcdet FROM 'data/askgo_epcdet.csv' WITH (FORMAT csv, HEADER true)

-- Tenant-scoped join/lookup indexes.
CREATE INDEX ix_epftet_t   ON epftet (tenant_id, serepftet);
CREATE INDEX ix_epftet_sup ON epftet (tenant_id, sercpttie);
CREATE INDEX ix_epfdet_t   ON epfdet (tenant_id, serepftet);
CREATE INDEX ix_epfdet_dt  ON epfdet (tenant_id);
CREATE INDEX ix_tiers_t    ON tiers  (tenant_id, sercpttie);
CREATE INDEX ix_budget_t   ON budget (tenant_id, pernum);
CREATE INDEX ix_epctet_t   ON epctet (tenant_id, serepctet);
CREATE INDEX ix_epcdet_t   ON epcdet (tenant_id, serepctet);

ANALYZE;
