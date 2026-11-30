# Guide global du backend

La carte du backend sur une page : ce que fait chaque dossier, et où regarder dans le code.

## L'application en un schéma

```mermaid
flowchart TD
  UI["Application React"] --> API["API REST Spring"]
  ERP["ERP<br/>JDBC · CSV · API"] --> CON["Connecteur"]
  CON --> LINK["Lien tenant ↔ connecteur"]
  LINK --> ACT["Activation"]
  ACT --> PIPE["Pipelines"]
  PIPE --> ENGINE["Moteur d'import et de détection"]
  ENGINE --> DOC["Documents"]
  DOC --> SERIES["Séries"]
  SERIES --> ANO["Anomalies"]
  ANO --> ALERT["Alertes"]
  ALERT --> FB["Retour utilisateur"]
  FB -.-> SERIES
  DOC --> BUDGET["Budget"]
  DOC & SERIES & ALERT & BUDGET --> DASH["Tableaux de bord"]
  API --> WIDGET["Widgets ERP"]
  WIDGET --> ALERT & ANO & BUDGET
```

## Les dossiers

```text
src/main/java/com/anomaly/detection/
├── config/       Câblage Spring, règles d'accès, contexte du tenant
├── security/     JWT, jetons des widgets, chiffrement
├── auth/         Connexion
├── tenant/       Comptes, liens ERP, activation
├── connector/    Définition des ERP
├── pipeline/     Flux d'import, planification
├── engine/       Lecture de l'ERP, normalisation, détection
├── document/     Documents normalisés
├── series/       Séries statistiques et anomalies
├── alert/        Alertes
├── feedback/     Décisions des utilisateurs
├── budget/       Allocations, consommation, prévisions, simulations
├── dashboard/    Statistiques
├── widget/       API des widgets intégrés
├── audit/        Journal d'activité
└── common/       Erreurs et outils partagés
```

Presque chaque dossier suit le même découpage :

```mermaid
flowchart LR
  WEB["web/<br/>contrôleur"] --> SVC["service/<br/>règles métier"]
  SVC --> REPO["repository/<br/>requêtes"]
  REPO --> DB[("PostgreSQL")]
  SVC --> MAP["mapper/<br/>entité ↔ DTO"]
  REPO --> ENT["entity/<br/>table"]
```

## Où regarder

| Pour comprendre… | Aller voir |
|---|---|
| Le démarrage de l'appli | `AnomalyDetectionApplication.java` |
| La configuration | `resources/application.yml`, `config/` |
| Qui a accès à quoi | `config/SecurityConfig.java` |
| Comment le tenant est choisi | `config/TenantFilter.java`, `TenantContext.java` |
| La connexion | `auth/AuthService.java`, `security/JwtService.java` |
| Les connecteurs ERP | `connector/` |
| L'activation d'un tenant | `tenant/service/TenantActivation*.java` |
| La configuration d'un pipeline | `pipeline/dto/config/`, `PipelineConfigService.java` |
| La planification | `pipeline/service/PipelineSchedulerManager.java` |
| L'exécution d'un import | `engine/executor/`, `engine/run/` |
| Lecture JDBC / CSV / API | `engine/adapter/` |
| Ligne brute → document | `engine/normalizer/DocumentNormalizer.java` |
| Clé de groupe | `engine/record/TypedRecordSupport.java` |
| Dédoublonnage | `engine/run/DeduplicationIndex.java` |
| Choix de la série | `engine/run/SeriesResolver.java` |
| Score d'un document | `engine/run/DocumentScorer.java`, `series/service/DetectionService.java` |
| Calculs Python | `engine/python/`, `resources/scripts/` |
| Règles de détection | `engine/checks/` |
| Création des alertes | `alert/service/AlertService.java` |
| Retour utilisateur | `feedback/service/FeedbackService.java` |
| Calculs du budget | `budget/service/` |
| Tableaux de bord | `dashboard/service/` |
| Widgets | `widget/`, `security/WidgetTokenService.java` |
| Réponses d'erreur | `common/exception/GlobalExceptionHandler.java` |
| Schéma de la base | `resources/db/migration/V1__baseline.sql` |

## Parcours de lecture

| Sujet | Ordre |
|---|---|
| Brancher un ERP | `connector/` → `tenant/` (lien + activation) → `pipeline/` |
| Un import | `PipelineExecutor` → `engine/adapter` → `engine/normalizer` → `engine/run` |
| La détection | `document/` → `series/` → `engine/checks` → `alert/` → `feedback/` |
| Le budget | `budget/service/config` → `allocation` → `core` → `analysis` → `simulation` |

> En clair : le connecteur décrit l'ERP, le pipeline décrit l'import, le moteur fait le travail, la série décrit la normale, l'anomalie est un écart, l'alerte demande une décision, le retour utilisateur garde cette décision.
