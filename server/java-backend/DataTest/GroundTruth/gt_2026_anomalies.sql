-- GroundTruth 2026 live rows. Load AFTER the initial import has built the series,
-- then run an incremental import so each row is scored against its series.

-- factures (2026)
-- NORMAL provisional rent
INSERT INTO factures VALUES (218,'groundtruth','2026-01-04',5000,'BROUILLON',10,100,1,NULL,'FAC-0218');
-- AMOUNT EXCEEDS -> CRITIQUE (band 4500..5500)
INSERT INTO factures VALUES (219,'groundtruth','2026-02-04',7000,'COMPTABILISE',10,100,1,NULL,'FAC-ANOM-RENT-CRIT');
-- AMOUNT EXCEEDS -> ALERTE (5800 vs max 5500)
INSERT INTO factures VALUES (220,'groundtruth','2026-03-04',5800,'COMPTABILISE',10,100,1,NULL,'FAC-ANOM-RENT-ALERT');
-- SEASONAL AMOUNT: 3000 in July (mu_jul~1150) -> CRITIQUE
INSERT INTO factures VALUES (221,'groundtruth','2026-07-08',3000,'COMPTABILISE',20,200,2,NULL,'FAC-ANOM-ELEC-SEASON');
-- CONTRAST: 1550 in July -> normal (seasonal band ~1400..1700)
INSERT INTO factures VALUES (222,'groundtruth','2026-07-20',1550,'COMPTABILISE',20,200,2,NULL,'FAC-ELEC-JUL-OK');
-- AMOUNT BELOW: 900 vs min ~1700 -> anomaly
INSERT INTO factures VALUES (223,'groundtruth','2026-06-15',900,'COMPTABILISE',10,300,3,NULL,'FAC-ANOM-FOURN-LOW');
-- DUPLICATE pair A
INSERT INTO factures VALUES (224,'groundtruth','2026-02-12',3500,'COMPTABILISE',40,500,5,NULL,'FAC-ANOM-CONS-DUP-A');
-- DUPLICATE pair B (same date/amount/supplier)
INSERT INTO factures VALUES (225,'groundtruth','2026-02-12',3500,'COMPTABILISE',40,500,5,NULL,'FAC-ANOM-CONS-DUP-B');

-- commandes (2026)
-- VOLUME: 6000 vs ~2000 series
INSERT INTO commandes VALUES (81,'groundtruth','2026-03-01',6000,'EN_COURS',20,200,2,'CMD-ANOM-VOLUME');
-- TOO_MANY: 5 orders in one month
INSERT INTO commandes VALUES (82,'groundtruth','2026-04-03',2000,'EN_COURS',20,200,2,'CMD-ANOM-MANY-1');
-- TOO_MANY: 5 orders in one month
INSERT INTO commandes VALUES (83,'groundtruth','2026-04-04',2000,'EN_COURS',20,200,2,'CMD-ANOM-MANY-2');
-- TOO_MANY: 5 orders in one month
INSERT INTO commandes VALUES (84,'groundtruth','2026-04-05',2000,'EN_COURS',20,200,2,'CMD-ANOM-MANY-3');
-- TOO_MANY: 5 orders in one month
INSERT INTO commandes VALUES (85,'groundtruth','2026-04-06',2000,'EN_COURS',20,200,2,'CMD-ANOM-MANY-4');
-- TOO_MANY: 5 orders in one month
INSERT INTO commandes VALUES (86,'groundtruth','2026-04-07',2000,'EN_COURS',20,200,2,'CMD-ANOM-MANY-5');
