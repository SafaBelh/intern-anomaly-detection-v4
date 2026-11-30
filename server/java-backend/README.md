# AnomalyIQ — le backend Java

Pour une vue d'ensemble du produit (backend + frontend), voir le [README racine](../../README.md). Ici, on parle seulement du backend.

## En bref

AnomalyIQ détecte les anomalies dans les documents récurrents d'un client (factures et commandes venant de son ERP) et suit la consommation du budget. Le moteur apprend la **forme statistique normale** de chaque flux récurrent (une « série ») et signale ce qui s'en écarte : mauvais montants, doublons, documents attendus qui ne sont pas arrivés, volume ou rythme inhabituels. Les cas sérieux deviennent des alertes.

Le choix de conception principal : **les colonnes propres à chaque ERP sont de la configuration, pas du code**. Un *connecteur* traduit n'importe quel schéma ERP vers un seul contrat de document générique, et un seul moteur sert tous les types de documents.

Le backend Spring Boot est un **monolithe modulaire multi-tenant** : il importe les données ERP, les normalise en documents génériques, construit les séries, détecte les anomalies, lève les alertes, calcule le budget, et sert l'interface React et les widgets intégrés. Tous les tenants partagent une seule base PostgreSQL, séparés par `tenant_id`.

| Pour aller plus loin | Fichier |
|---|---|
| Le rôle de chaque dossier et fichier | [SERVER_STRUCTURE.md](SERVER_STRUCTURE.md) |
| Les règles métier (LEARNING / READY / DORMANT, lignes écartées, seuils) | [BUSINESS_RULES.md](BUSINESS_RULES.md) |
| La documentation complète, partie par partie | [DOCUMENTATION/](../../DOCUMENTATION/) |

## Ordre de lecture conseillé

1. Ce README.
2. `src/main/resources/application.yml` : réglages et variables d'environnement.
3. [config/CONFIG_README.md](src/main/java/com/anomaly/detection/config/CONFIG_README.md) : contexte tenant et sécurité.
4. [connector/CONNECTOR_README.md](src/main/java/com/anomaly/detection/connector/CONNECTOR_README.md) : configuration des connecteurs.
5. [pipeline/PIPELINE_README.md](src/main/java/com/anomaly/detection/pipeline/PIPELINE_README.md) : les pipelines.
6. [engine/ENGINE_README.md](src/main/java/com/anomaly/detection/engine/ENGINE_README.md) : import, normalisation, contrôles.
7. [document/DOCUMENT_README.md](src/main/java/com/anomaly/detection/document/DOCUMENT_README.md) : le document générique.
8. [series/SERIES_README.md](src/main/java/com/anomaly/detection/series/SERIES_README.md) : profils et anomalies.
9. [budget/BUDGET_README.md](src/main/java/com/anomaly/detection/budget/BUDGET_README.md) : calculs budget.
10. [widget/WIDGET_README.md](src/main/java/com/anomaly/detection/widget/WIDGET_README.md) et [security/SECURITY_README.md](src/main/java/com/anomaly/detection/security/SECURITY_README.md) : jetons JWT des widgets.

## Ce que fait le backend

```mermaid
flowchart TD
  ERP["Source ERP : JDBC / API / CSV"] --> Connector["Config du connecteur"]
  Connector --> Pipeline["Pipeline"]
  Pipeline --> Engine["Moteur : adaptateur + normaliseur"]
  Engine --> Documents["Documents génériques"]
  Documents --> Series["Séries et détection"]
  Series --> Anomalies["Anomalies"]
  Anomalies --> Alerts["Alertes"]
  Documents --> Budget["Budget"]
  Alerts --> UI["Interface React et widgets"]
  Budget --> UI
```

Les noms de colonnes ERP (`SERCBU`, `SERART`, `PTRCLE1`…) n'apparaissent que dans les données de test et les exemples de connecteurs. Les connecteurs associent les colonnes source à des rôles et des dimensions normalisés.

## Technologies

| Sujet | Outil |
|---|---|
| Framework | Spring Boot 4 |
| Langage | Java 25 |
| Persistance | Spring Data JPA + PostgreSQL |
| Migrations | Flyway |
| Mapping | MapStruct |
| JSON | Jackson 3 |
| Sécurité | Spring Security + JWT |
| Scripts de détection | Python, dans `src/main/resources/scripts` |
| Lecture CSV | Apache Commons CSV |
| Bases lues par les connecteurs | PostgreSQL, Oracle, CSV (via H2) |

## Commandes

À lancer depuis le dossier qui contient `pom.xml`.

```powershell
mvn -q -DskipTests compile
mvn spring-boot:run
mvn test
```

Après une modification Java ou de ressources, lancer au moins la compilation.

## Configuration

La configuration principale est dans `src/main/resources/application.yml`.
- **Lancement direct** (sans Docker) : mettre un `.env` dans `server/.env` (voir `server/.env.example`) ; `AnomalyDetectionApplication` le lit au démarrage.
- **Docker** : les secrets viennent de l'environnement (voir le `.env` / `.env.example` à la racine).

Le fichier `.env` est dans `.gitignore` : on n'y met jamais de vrais secrets dans Git.

| Variable | Rôle |
|---|---|
| `DB_URL` | URL de la base PostgreSQL d'AnomalyIQ. Par défaut, `anomaly_db` en local. |
| `DB_USERNAME` | Utilisateur de la base. Par défaut `postgres`. |
| `DB_PASSWORD` | Mot de passe de la base. Obligatoire. |
| `ADMIN_PASSWORD` | Mot de passe de l'admin. Obligatoire. |
| `JWT_SECRET` | Secret de signature des JWT de l'application. Obligatoire. |
| `JWT_SECRET_CONFIGURED` | Indique qu'un secret JWT explicite est configuré. |
| `JWT_EXPIRATION` | Durée de vie du JWT de l'application, en millisecondes. |
| `ENCRYPTION_KEY` | Clé utilisée par `AttributeEncryptor` pour chiffrer les identifiants enregistrés. Obligatoire. |
| `PYTHON_EXECUTABLE` | L'exécutable Python utilisé par le moteur de détection. |
| `PYTHON_ENGINE_REQUIRED` | `true` par défaut ; `false` seulement en développement local. |
| `WIDGET_TOKEN_MAX_LIFETIME_MINUTES` | Durée de vie maximale d'un jeton widget, 10 minutes par défaut. |
| `MAX_PAGE_SIZE` | Taille maximale d'une page de résultats, 2000 par défaut. |
| `UPLOADS_DIR` | Dossier des fichiers CSV envoyés. |

Le chemin de base de l'API est `/api` : un contrôleur mappé sur `/documents` répond sur `/api/documents`.

## Structure

```txt
<racine-backend>/
  DataTest/                  Jeux de test et exemples de connecteurs
  src/main/java/com/anomaly/detection/
    alert/                   Alertes
    audit/                   Journal d'audit
    auth/                    Connexion et jeton
    budget/                  Allocations, prévision, analyse, simulation
    common/                  Outils partagés et exceptions
    config/                  Sécurité, contexte tenant, datasource, config
    connector/               Connecteurs ERP, schéma, profileur
    dashboard/               Chiffres des tableaux de bord admin et tenant
    document/                Document générique et lecture
    engine/                  Import, normalisation, contrôles, pont Python
    feedback/                Décisions sur les alertes
    pipeline/                Pipelines : CRUD, config, exécutions, planification
    security/                JWT, chiffrement, vérification des jetons widget
    series/                  Séries, prévisions, anomalies
    tenant/                  Tenants, connexions ERP, activations
    widget/                  API des widgets intégrés
  src/main/resources/
    application.yml          Configuration
    db/migration/            Migrations Flyway
    scripts/                 Scripts Python de détection
    static/widgets/embed/    Bundle ESM des widgets, servi aux ERP
```

### La forme d'un module

Chaque module suit le même découpage (il ne crée que les dossiers dont il a besoin) :

```txt
<module>/
  entity/       entités JPA (les objets enregistrés)
  enums/        énumérations du module
  dto/          DTO de requête / réponse
  mapper/       mappers MapStruct (entité <-> DTO)
  repository/   repositories Spring Data
  service/      logique métier ; les gros services sont découpés en plusieurs classes
  web/          contrôleurs REST (sous /api)
  <MODULE>_README.md
```

Avec ce découpage, on voit tout de suite où sont la forme des données, la persistance et les endpoints HTTP.

## Rôle de chaque module

| Module | Rôle |
|---|---|
| `alert` | Lecture des alertes, changement de statut. |
| `audit` | Journal d'audit et lecture admin. |
| `auth` | Connexion, rôles, réponse avec le jeton. |
| `budget` | Allocations, pointeurs, prévisions, simulations, vues budget du tenant. |
| `common` | Outils SQL / JSON / nombres et exceptions globales. |
| `config` | Contexte et filtre tenant, sécurité, CORS, pagination, datasource, initialisation. |
| `connector` | Config des connecteurs ERP, découverte du schéma, modèles de pipeline, config widget. |
| `dashboard` | Statistiques des tableaux de bord admin et tenant. |
| `document` | Le document générique normalisé. |
| `engine` | Exécution des imports, adaptateurs, normaliseur, contrôles, pont Python. |
| `feedback` | Décisions et commentaires sur les alertes. |
| `pipeline` | Cycle de vie des pipelines, config, exécutions, journaux, planification. |
| `security` | JWT de l'application, attributs chiffrés, vérification des jetons widget signés par l'ERP. |
| `series` | Profils statistiques, prévisions, lecture des anomalies. |
| `tenant` | CRUD des tenants, connexions ERP, activations. |
| `widget` | Les endpoints publics des widgets. |

## Notions clés

| Notion | Sens |
|---|---|
| **Contexte tenant** | Chaque requête de données tourne dans un tenant. L'admin du moteur peut envoyer `X-Tenant-ID` ; un utilisateur tenant est limité à son tenant. `TenantFilter` et `TenantContext` s'en occupent. |
| **Connecteur** | Dit comment joindre et lire une source ERP : connexion, schéma découvert, modèles de pipeline, rôles des champs, mapping budget, clé publique widget, correspondance des tenants, valeurs d'activation. |
| **Pipeline** | Un flux d'import d'un tenant : config source, planification, mapping, exécutions, journaux, curseur d'import, tolérances, construction des séries et détection. |
| **Document générique** | L'enregistrement normalisé lu par l'Explorateur, les séries, les anomalies, les alertes et le budget. Des champs communs + `extraData` pour les dimensions configurées. |
| **Série** | Le profil statistique d'un groupe de documents : volume, moyenne, dispersion, état, rythme, saisonnalité, prévision. |
| **Pointeur budget** | Une clé stable construite à partir d'axes logiques, par exemple `centre=30\|article=300`. Le même pointeur peut venir de colonnes différentes dans les tables factures, commandes et budget. |

## Une exécution de pipeline, de bout en bout

```mermaid
sequenceDiagram
  participant Scheduler as Planificateur
  participant Pipeline as PipelineRunService
  participant Engine as GenericPipelineRunExecutor
  participant Adapter as DataSourceAdapter
  participant Normalizer as DocumentNormalizer
  participant Series as Services séries
  participant Alert as AlertService
  Scheduler->>Pipeline: lance l'exécution
  Pipeline->>Engine: exécute le pipeline
  Engine->>Adapter: lit les lignes
  Adapter-->>Engine: lignes source
  Engine->>Normalizer: lignes → Document
  Normalizer-->>Engine: documents normalisés
  Engine->>Series: trouve / construit / note les séries
  Series-->>Engine: anomalies
  Engine->>Alert: alertes au-dessus du seuil
  Engine-->>Pipeline: statut et journaux
```

## La formule du budget

Le backend fait tous les calculs budget.

```txt
A  = budget alloué
Eo = commandes engagées ouvertes
Ef = commandes engagées définitives / livrées
L  = factures liquidées (définitives)
Fc = factures en cours

restantRéel        = A - L
detteÀLiquider     = max(0, Ef - L)
engagementRetenu   = max(Eo + Ef, L + Fc)
disponibleProjeté  = A - engagementRetenu
tauxConsommation   = L / A
```

Avec les données GroundTruth 2025 :

```txt
A = 152 000      Eo + Ef = 38 483      L = 123 713      Fc = 0

engagementRetenu  = max(38 483, 123 713 + 0) = 123 713
disponibleProjeté = 152 000 - 123 713        = 28 287
```

Le `max` évite de compter deux fois le même euro quand une commande devient une facture. Le détail de chaque onglet est dans [DOCUMENTATION/12-budget/onglets.md](../../DOCUMENTATION/12-budget/onglets.md).

## Les jetons des widgets

Les widgets intégrés utilisent des JWT courts signés par l'ERP :

```mermaid
sequenceDiagram
  participant Browser as Navigateur ERP
  participant ERP as Backend ERP
  participant Widget as Widget JS
  participant API as Backend AnomalyIQ
  Browser->>ERP: demande un jeton widget
  ERP-->>Browser: JWT RS256
  Widget->>API: /api/widgets avec Bearer JWT
  API->>API: vérifie clé publique du connecteur, émetteur, audience, expiration, droits
  API-->>Widget: données du tenant
```

La clé privée reste chez l'ERP. Le connecteur garde la clé publique et les infos de vérification.

## Carte de l'API

| Sujet | Préfixe |
|---|---|
| Authentification | `/auth` |
| Connecteurs (admin) | `/admin/connectors` |
| Tenants | `/admin/tenants`, `/admin/tenant-connections`, `/admin/tenant-activations` |
| Pipelines | `/pipelines`, `/admin/pipelines` |
| Documents | `/documents`, `/admin/documents` |
| Séries et anomalies | `/pipelines/{id}/series`, `/anomalies` |
| Alertes | `/alerts`, `/admin/alerts` |
| Décisions | `/feedback` |
| Budget | `/budget`, `/budget/allocations`, endpoints budget du tenant |
| Tableaux de bord | `/stats`, `/admin/stats` |
| Widgets | `/widgets` |

Le README de chaque module détaille ses endpoints.

## Avant de pousser une modification

Depuis le dossier du backend :

```powershell
mvn -q -DskipTests compile
```

Pour une modification de persistance ou de calcul, lancer aussi les tests concernés (ou en ajouter). Pour une migration, démarrer l'application sur une base jetable et vérifier la validation Flyway.
