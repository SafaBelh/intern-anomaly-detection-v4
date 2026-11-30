# 05 — Connecteur ERP (`connector/`)

## En bref

Un **connecteur** décrit un ERP : comment s'y connecter, quel SQL lire, à quoi sert chaque colonne, quels statuts sont provisoires ou définitifs, et quels pipelines créer. Un connecteur sert à plusieurs tenants (un lien par tenant, voir [04](../04-tenant/)).

## Schéma

```mermaid
flowchart TB
  subgraph id["Identité"]
    A["name · type · familyKey"]
  end
  subgraph conn["Accès aux données 🔒"]
    B["jdbc_url · jdbc_user · jdbc_password<br/>api_endpoint · api_token · sources CSV"]
  end
  subgraph map["Lecture"]
    D["SQL de l'adaptateur · rôles des colonnes<br/>dimensions · statuts"]
  end
  subgraph tmpl["Ce qu'on construit"]
    F["modèles de pipeline · modèle de budget<br/>liste des tenants · config des widgets"]
  end
  subgraph auth["Widgets"]
    G["clé publique · émetteur"]
  end
```

```mermaid
flowchart LR
  T["Modèle<br/>tables · mapping · regroupement · tolérances"] --> CFG["PipelineConfigDTO"]
  C["Connecteur<br/>URL · identifiants · jeton"] --> CFG
  CFG --> EX["Moteur (partie 07)"]
```

## Fichiers clés

| Fichier | Rôle |
|---|---|
| [`entity/ErpConnector.java`](../../server/java-backend/src/main/java/com/anomaly/detection/connector/entity/ErpConnector.java) | La définition de l'ERP (identifiants chiffrés, JSON de config) |
| [`service/ErpConnectorService.java`](../../server/java-backend/src/main/java/com/anomaly/detection/connector/service/ErpConnectorService.java) | Point d'entrée : CRUD + délégation aux services spécialisés |
| [`service/SchemaDiscoveryService.java`](../../server/java-backend/src/main/java/com/anomaly/detection/connector/service/SchemaDiscoveryService.java) | Tester la connexion, prévisualiser le SQL |
| [`service/PipelineTemplateService.java`](../../server/java-backend/src/main/java/com/anomaly/detection/connector/service/PipelineTemplateService.java) | Modèle + connecteur → configuration de pipeline |
| [`service/SeriesProfilerService.java`](../../server/java-backend/src/main/java/com/anomaly/detection/connector/service/SeriesProfilerService.java) | « Analyse avancée » : note les regroupements possibles |
| `WidgetConfigService`, `ErpConnectorFamilyService`, `ConnectorCsvSourceService` | Widgets, duplication d'un connecteur, upload de CSV |

## Comment ça marche

**1. L'admin colle un SQL** — un seul `SELECT` en lecture seule. Le moteur l'exécute tel quel, emballé ainsi :

```sql
SELECT * FROM ( <le SELECT de l'admin> ) src
WHERE <statuts> AND <fenêtre de dates> AND <curseur> AND <tenant>
```

Protections : un seul `SELECT`/`WITH`, mots interdits (`insert`, `update`, `drop`…), connexion en lecture seule, timeout, nombre de lignes limité pour l'aperçu.

**2. L'admin donne un rôle à chaque colonne** — exemple AskGo :

| Colonne | Rôle |
|---|---|
| `serepfdet` | Clé |
| `facdat` | Date |
| `locbruliq` | Montant |
| `epfintsta` | Statut |
| `tenant_id` | Tenant |
| `sercbu`, `serart`, `sernat`, `fournisseur` | Dimensions |

Puis il choisit le regroupement des séries (ex. `groupBy = [sercbu, serart]`) et le pointeur budget (mêmes colonnes). Tout est enregistré dans `pipelineTemplatesJson`.

**3. À l'activation**, `buildConfigFromTemplate` assemble le modèle (le *quoi*) et le connecteur (le *comment s'y connecter*). Le type est déduit de la clé si besoin : contient `commande` → `COMMANDE`, sinon `FACTURE`.

**4. Le profileur (« Analyse avancée »)** aide à choisir le regroupement **avant** de déployer :
- essaie jusqu'à 40 combinaisons de 1 à 3 dimensions ;
- compte les séries et les séries exploitables (12 documents ou plus) ;
- donne une note de qualité de 0 à 100 :

| Critère | Poids |
|---|---|
| Stabilité des montants | 30 % |
| Nombre de documents | 20 % |
| Signal du montant | 20 % |
| Régularité du rythme | 15 % |
| Saisonnalité | 10 % |
| Absence de tendance | 5 % |

**À noter**
- URL JDBC, mot de passe et jeton d'API sont chiffrés en base (voir [02](../02-security/)).
- Un connecteur utilisé par des tenants ne peut pas être supprimé ; le message donne la liste des tenants.
- `SchemaDiscoveryService` sert au réglage (aperçu de quelques lignes) ; `JdbcAdapter` sert à l'import réel (toutes les lignes).
- Le moteur ne lit pas le SQL : c'est la base de l'ERP qui l'exécute, et les noms de colonnes viennent des métadonnées du résultat.

**Routes** (`/api/admin/connectors`, admin seulement) : CRUD, `preview-connection`, `adapter-preview`, `profile-grouping`, `csv-source`, `duplicate`, `widget-config`, `budget-config`, `validate-pipelines`.
