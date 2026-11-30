# Test d'import CSV (sans base de données)

Ce test montre qu'un pipeline peut lire des **fichiers CSV envoyés** à la place d'une source JDBC / Oracle, et **où ces fichiers sont enregistrés**.

## Les fichiers

| Fichier | Contenu |
|---|---|
| `data/factures.csv` | 650 factures (`invoice_id, supplier_code, cost_center, invoice_date, amount, status`) |
| `data/suppliers.csv` | 10 fournisseurs (`supplier_code, supplier_name, category`) |
| `csvtest_standalone.json` | Pipeline standalone prêt à importer (type de source = CSV) |
| `GROUND_TRUTH.md` | Les anomalies prévues |

## Les étapes

```mermaid
flowchart LR
  A["Importer csvtest_standalone.json"] --> B["Déposer factures.csv + suppliers.csv"]
  B --> C["Exécuter (aperçu H2)"]
  C --> D["Créer le pipeline"]
  D --> E["Anomalies"]
```

1. Se connecter en admin → **Pipelines** → **Créer** (standalone) → **Importer un JSON**.
2. Choisir `csvtest_standalone.json`. Le formulaire s'ouvre déjà rempli (source **CSV**, SQL de jointure, rôles, regroupement par `cost_center`).
3. **Déposer les deux fichiers dans la zone CSV** (`data/factures.csv` et `data/suppliers.csv`). Le **nom du fichier devient le nom de la table** : on garde donc `factures.csv` et `suppliers.csv`, les noms utilisés par le SQL (`from factures f left join suppliers s ...`). Le bouton **Exécuter** s'utilise une fois les fichiers déposés.
4. **Exécuter** pour voir l'aperçu (le SQL tourne sur les CSV dans une base H2 en mémoire), puis **Créer le pipeline**. À la création, les fichiers sont envoyés au backend (`uploads/`) et l'exécution les lit à partir de là.
5. Ouvrir **Anomalies** : on voit les factures signalées (montant hors de ±10 % de la série de leur centre de coût).

## Où sont enregistrés les CSV

Les fichiers vont dans `app.uploads.dir` (clé de config, `uploads` par défaut), jamais dans la base :

| Mode de lancement | Emplacement | Nom du fichier |
|---|---|---|
| **Docker** | `/app/uploads` dans le conteneur **backend** (gardé dans le volume `uploads`) | `<pipelineId>_<alias>.csv` |
| **Local `mvn spring-boot:run`** | `<dossier de travail du backend>/uploads/` | `<pipelineId>_<alias>.csv` |
| **Source CSV d'un connecteur** (pas standalone) | même dossier `uploads/` | `connector_<connectorId>_<table>.csv` |

Pour les voir sous Docker :

```
docker compose exec backend ls -la /app/uploads
```

Seul le **fichier** est sur le disque : la config du pipeline garde seulement le nom du fichier dans `tables[].csvFilePath`, et les lignes lues sont notées dans la base de l'application comme pour n'importe quelle source.
