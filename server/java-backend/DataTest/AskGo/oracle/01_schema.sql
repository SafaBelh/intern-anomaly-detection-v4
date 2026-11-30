connect askgo/askgo@//localhost:1521/FREEPDB1
BEGIN EXECUTE IMMEDIATE 'DROP TABLE budget CASCADE CONSTRAINTS'; EXCEPTION WHEN OTHERS THEN NULL; END;
/
CREATE TABLE budget (
  tenant_id varchar2(4000),
  ptrcle1 varchar2(4000),
  ptrcle2 varchar2(4000),
  budexe varchar2(4000),
  pernum varchar2(4000),
  mnttyp varchar2(4000),
  mnt01 varchar2(4000),
  mnt02 varchar2(4000),
  mnt03 varchar2(4000),
  mnt04 varchar2(4000),
  mnt05 varchar2(4000),
  mnt06 varchar2(4000),
  mnt07 varchar2(4000),
  mnt08 varchar2(4000),
  mnt09 varchar2(4000),
  mnt10 varchar2(4000),
  mnt11 varchar2(4000),
  mnt12 varchar2(4000),
  mnt13 varchar2(4000),
  mnt14 varchar2(4000),
  mnt15 varchar2(4000),
  mnt16 varchar2(4000),
  mnt17 varchar2(4000),
  mnt18 varchar2(4000),
  mnt19 varchar2(4000),
  mnt20 varchar2(4000)
);
BEGIN EXECUTE IMMEDIATE 'DROP TABLE epcdet CASCADE CONSTRAINTS'; EXCEPTION WHEN OTHERS THEN NULL; END;
/
CREATE TABLE epcdet (
  tenant_id varchar2(4000),
  serepcdet varchar2(4000),
  serepctet varchar2(4000),
  sercbu varchar2(4000),
  serart varchar2(4000),
  sernat varchar2(4000),
  locbrumnt varchar2(4000)
);
BEGIN EXECUTE IMMEDIATE 'DROP TABLE epctet CASCADE CONSTRAINTS'; EXCEPTION WHEN OTHERS THEN NULL; END;
/
CREATE TABLE epctet (
  tenant_id varchar2(4000),
  serepctet varchar2(4000),
  epcdat varchar2(4000),
  epcintsta varchar2(4000),
  sercpttie varchar2(4000)
);
BEGIN EXECUTE IMMEDIATE 'DROP TABLE epfdet CASCADE CONSTRAINTS'; EXCEPTION WHEN OTHERS THEN NULL; END;
/
CREATE TABLE epfdet (
  tenant_id varchar2(4000),
  serepfdet varchar2(4000),
  serepftet varchar2(4000),
  sercbu varchar2(4000),
  serart varchar2(4000),
  sernat varchar2(4000),
  locbruliq varchar2(4000),
  budexe varchar2(4000)
);
BEGIN EXECUTE IMMEDIATE 'DROP TABLE epftet CASCADE CONSTRAINTS'; EXCEPTION WHEN OTHERS THEN NULL; END;
/
CREATE TABLE epftet (
  tenant_id varchar2(4000),
  serepftet varchar2(4000),
  sercpttie varchar2(4000),
  facdat varchar2(4000),
  epfintsta varchar2(4000),
  locnetmnt varchar2(4000)
);
BEGIN EXECUTE IMMEDIATE 'DROP TABLE tiers CASCADE CONSTRAINTS'; EXCEPTION WHEN OTHERS THEN NULL; END;
/
CREATE TABLE tiers (
  tenant_id varchar2(4000),
  sercpttie varchar2(4000),
  tienom1 varchar2(4000),
  sertie varchar2(4000),
  tiecod varchar2(4000)
);
COMMIT;
