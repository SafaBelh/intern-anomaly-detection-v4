# AnomalyIQ — les jeux de test

Quatre jeux de test complets sont ici. **Tout est versionné** (données, JSON des connecteurs, docs) : un clone neuf peut refaire chaque test. Ce fichier est le sommaire ; chaque jeu a son propre `*.md` détaillé.

| Jeu | Type de source | Base | Fichier connecteur | Tenant(s) / émetteur | Ce qu'il montre |
|---|---|---|---|---|---|
| **AskGo** | JDBC (Postgres) | `askgo` | `AskGo/askgo_connector.json` | inami · ordi · kce / `askgo` | Le multi-tenant : 3 clients réels dans une base au format INAMI, séparés par `tenant_id`, sans mélange |
| **GroundTruth** | JDBC (Postgres) | `gt_source` | `GroundTruth/gt_connector_adapter.json` | groundtruth / `groundtruth` | Tout est connu à l'avance : séries, tolérance, saisonnalité, factures + commandes, budget, jointures |
| **GroundTruthInami** | JDBC (Postgres) | `gt_inami_source` | `GroundTruthInami/gti_connector.json` | inamigt / `inamigt` | La *forme* réelle d'INAMI avec des données *propres* |
| **CsvTest** | Envoi de CSV (sans base) | — | `CsvTest/csvtest_standalone.json` | standalone | L'import depuis des fichiers CSV, voir [CsvTest/README_CSV_TEST.md](CsvTest/README_CSV_TEST.md) |

`InamiData/`, `KceData/` et `OrdiData/` sont les **exports réels des clients** qui servent à *construire* la base AskGo (`AskGo/build_askgo.py`). Ce sont des données d'entrée : on ne les charge pas directement.

## À savoir avant d'importer un connecteur

| Point | Détail |
|---|---|
| **Nom d'hôte sous Docker** | Les connecteurs versionnés utilisent `jdbc:postgresql://localhost:5432/...` pour le local. **Dans Docker, l'hôte de la base est `db`**. À l'import dans l'application Docker, mettre `db` dans l'URL JDBC (ex. `jdbc:postgresql://db:5432/askgo`), utilisateur `postgres`, mot de passe = `DB_PASSWORD` de `server/.env`. |
| **Chargement automatique sous Docker** | Au premier `docker compose up` (volume vide), les bases `askgo` et `gt_source` sont créées et remplies automatiquement (`docker/pg-init/10-askgo.sh`, `20-groundtruth.sh`). GroundTruthInami se charge **à la demande** (commandes plus bas). |

## AskGo — 3 tenants dans une base

Détails : `AskGo/ASKGO_MULTITENANT.md`.

- **Chargement** — Docker : automatique au premier `docker compose up` (depuis `askgo_pgadmin.sql`). Local : `AskGo/load_askgo.ps1` (crée la base `askgo` et charge les 3 clients).
- **Dans l'application** :
  1. Intégrations → **Importer un connecteur** → `askgo_connector.json` (hôte JDBC `db` sous Docker).
  2. Étape **Tenants** → **Importer fichier** → `askgo_tenants.json` : crée et relie `inami / ordi / kce`. Les identifiants sont seulement dans ce fichier ; les changer avant un vrai usage.
  3. **Enregistrer + Déployer**, puis ouvrir **Anomalies / Alertes / Budget** pour chaque tenant.
- **Widgets** : émetteur `askgo`. Lancer la démo widget avec `WIDGET_ISSUER=askgo WIDGET_EXTERNAL_ID=inami` (voir [widget-demo/README.md](../../../widget-demo/README.md)).
- `AskGo/askgo_standalone.json` est un pipeline standalone pour un seul tenant (Pipelines → Importer un JSON), pour suivre un seul client sans le connecteur complet.

## GroundTruth — tout est connu à l'avance

Détails : `GroundTruth/GROUND_TRUTH.md` (liste exacte des anomalies prévues).

1. **Charger l'historique** dans la base `gt_source` :
   - Docker : automatique au premier `docker compose up` (depuis `gt_source.sql`). Si le volume existait déjà, le charger une fois à la main :
     ```
     docker compose exec -T db psql -U postgres -c "CREATE DATABASE gt_source;"
     docker compose exec -T db psql -U postgres -d gt_source < server/java-backend/DataTest/GroundTruth/gt_source.sql
     ```
   - Local : créer la base, puis `psql -U postgres -d gt_source -f gt_source.sql`.
2. **Importer** `gt_connector_adapter.json` (sous Docker : URL `jdbc:postgresql://db:5432/gt_source`, utilisateur `postgres`, mot de passe = `DB_PASSWORD`), puis déployer le tenant `groundtruth`. Ce premier import construit les séries à partir de l'historique.
3. **Charger les anomalies 2026**, seulement *après* ce premier import (pour qu'elles soient notées par rapport aux séries, et non apprises comme historique), puis lancer un import incrémental :
   - Docker : `docker compose exec -T db psql -U postgres -d gt_source < server/java-backend/DataTest/GroundTruth/gt_2026_anomalies.sql`
   - Local : `psql -U postgres -d gt_source -f gt_2026_anomalies.sql`

Chaque chiffre de série et d'anomalie est vérifié à l'avance : on peut comparer directement avec ce que montre le moteur.

## GroundTruthInami — la forme d'INAMI, avec des données propres

Détails : `GroundTruthInami/GROUND_TRUTH_INAMI.md`.

- **Chargement** dans `gt_inami_source` — Local : `GroundTruthInami/load_groundtruth.ps1` (crée la base, charge `gti_source.sql` + `gti_2026_anomalies.sql`). Docker : mêmes commandes `psql` que GroundTruth, sur la base `gt_inami_source`, avec `gti_source.sql` puis `gti_2026_anomalies.sql`.
- **Utilisation** : importer `gti_connector.json`, déployer le tenant `inamigt`. C'est la **cible par défaut de la démo widget** (émetteur `inamigt`).
- Comme la *forme* est celle d'INAMI et le *contenu* est propre, ce jeu permet de séparer ce qui vient du moteur de ce qui vient de la qualité des données source.

## CsvTest — l'import par fichiers CSV (sans base)

Détails : [CsvTest/README_CSV_TEST.md](CsvTest/README_CSV_TEST.md).

Pas de base. Importer `csvtest_standalone.json` (Pipelines → Importer un JSON), déposer `CsvTest/data/factures.csv` + `suppliers.csv` dans la zone CSV (le nom du fichier devient le nom de la table), puis **Exécuter** et **Créer**. L'application lit alors des fichiers CSV à la place d'une source JDBC.
