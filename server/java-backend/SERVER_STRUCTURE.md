# AnomalyIQ Backend — Structure Guide (folders, subfolders, and every file's role)

This is the **map of the backend**. Read it top to bottom once, then use it as a
lookup: "where does X live and what is this file for?" It is written for someone
new to Java and to this project. The high-level overview and how-to-run live in
[`README.md`](README.md); this document is the exhaustive structure reference.

- **303 Java files**, one Spring Boot application, package root `com.anomaly.detection`.
- **17 feature packages** + 3 infrastructure packages (`config`, `common`, `security`) + the cross-feature `engine`.

---

## 1. What the server is (context)

AnomalyIQ is a multi-tenant SaaS that ingests business documents (invoices,
orders, …) from a client's ERP, learns the *normal statistical shape* of each
recurring flow, and flags anomalies (wrong amount, duplicate, missing, unusual
volume/rhythm) plus tracks budget consumption. The backend is a **modular
monolith**: all tenants share one PostgreSQL database, isolated logically by
`tenant_id`. ERP-specific column names are **configuration, not code** — a
*connector* maps any ERP schema onto one generic `Document`, and a single engine
serves every document type.

## 2. How a run flows (so the file roles make sense)

```
Connector (template)  ──activates──▶  Pipeline (per tenant)
        │
        ▼   PipelineExecutor orchestrates STEP 1..N:
  ImportCursorResolver ▶ Adapter (JDBC/CSV/API fetch) ▶ DocumentNormalizer
  ▶ RunDocumentProcessor (status filter, dedup, SeriesResolver) ▶ DocumentScorer
  (Python detect.py + checks) ▶ MissingScanner ▶ RunFinalizer
        │
        ▼
  Documents ─▶ Series ─▶ Anomalies ─▶ Alerts        Budget reads Documents/source
        │
        ▼
  Controllers (web/) expose all of this at /api/**
```

Building a series baseline is a **separate job**: `SeriesService.confirm` →
`compute_series.py` (μ/σ/rhythm/seasonality), after which `PostImportRescorer`
re-scores.

## 3. The layered convention (the same shape in every feature)

Each feature package uses these sub-packages (only the ones it needs):

| Sub-package | Holds | Plain meaning |
|---|---|---|
| `entity/` | JPA `@Entity` classes | the tables / persisted objects |
| `enums/` | enumerations | fixed sets of values (status, type…) |
| `dto/` | Data Transfer Objects | shapes sent to / received from the API |
| `mapper/` | MapStruct mappers | convert entity ⇄ DTO |
| `repository/` | Spring Data interfaces | database queries |
| `service/` | business logic | the actual work; big ones split into collaborators |
| `web/` | `@RestController`s | HTTP endpoints under `/api` |

So `Alert.java` in `alert/entity/` is the table; `AlertDTO` is what the API
returns; `AlertRepository` queries it; `AlertService` is the logic;
`AlertController` is the endpoint. Once you know this pattern, every feature reads
the same way.

---

## 4. Top-level map

| Package | Role |
|---|---|
| `alert` | Alerts raised from serious anomalies; status lifecycle. |
| `audit` | Audit log of actions. |
| `auth` | Login and JWT issuance. |
| `budget` | Budget allocations, analysis, preview, simulation, forecasting. |
| `common` | Shared utilities and the global exception handler. |
| `config` | Spring configuration: security, tenancy, datasource, CORS, startup seeding. |
| `connector` | ERP connector definitions, schema discovery, series profiler, widget config. |
| `dashboard` | Admin + tenant dashboard read models. |
| `document` | The generic normalized `Document` (every ingested record). |
| `engine` | The ingestion + detection engine (adapters, normalizer, checks, Python bridge, run steps). |
| `feedback` | User feedback/decisions on alerts and anomalies. |
| `pipeline` | Pipeline lifecycle, config, runs, run logs, scheduling. |
| `security` | JWT service, attribute encryption, ERP-signed widget token verification. |
| `series` | Statistical series, detection results (anomalies), forecasts. |
| `tenant` | Tenants, ERP connections, activation jobs. |
| `widget` | Public widget API (JWT-authenticated). |
| `AnomalyDetectionApplication.java` | The Spring Boot entry point (`main`). |

Resources (not Java) live in `src/main/resources/`: `application.yml` (config),
`db/migration/` (Flyway V1–V3), `scripts/` (`detect.py`, `compute_series.py`),
`static/widgets/embed/` (built widget bundle).

---

## 5. Per-feature file roles

### `alert/` — alerts
```
alert/
  dto/         AlertDTO (alert shape for API), UpdateAlertStatusRequest (status-change body)
  entity/      Alert (the alert table)
  enums/       AlertStatus (PENDING/…)
  mapper/      AlertMapper (Alert ⇄ AlertDTO)
  repository/  AlertRepository (queries)
  service/     AlertService (create-if-score≥threshold, filter, status updates)
  web/         AlertController (tenant), AdminAlertController (engine-admin)
```

### `audit/` — audit trail
```
audit/
  AuditLogRepository        queries on the audit log
  entity/AuditLog           the audit-log table
  web/AuditLogController     endpoint to read the audit log
```

### `auth/` — authentication
```
auth/
  AuthService                validate credentials, issue token
  dto/LoginRequest           login body (username/password)
  dto/LoginResponseDTO       login response (user + token)
  dto/TokenResponse          the JWT payload wrapper
  enums/Role                 ADMIN / TENANT
  web/AuthController          POST /auth/login
```

### `budget/` — budget intelligence (largest service area)
```
budget/
  dto/        13 DTOs: allocations, axes, forecast, formula, preview settings,
              simulation, template, etc. (API shapes for budget screens)
  entity/BudgetAllocation      the allocation table (budget A per axis/period)
  repository/BudgetAllocationRepository
  service/allocation/   fetch + import + row-map + service for allocations
  service/analysis/     compute consumption vs allocation (calculator, kind, service, group breakdown)
  service/config/       AutomaticBudgetService, BudgetMappingService (axis mapping), FiscalPeriodResolver
  service/core/         BudgetService + calculators (details, alert, recalculation, consumption data)
  service/preview/      preview a budget before saving (calculator, context, context loader, service)
  service/shared/       BudgetForecaster, BudgetFormulaEvaluator, BudgetKeys, BudgetFormat (reused helpers)
  service/simulation/   scenario/what-if simulation (scenario, breakdown, data, alert calculators)
  service/tenant/       per-tenant + cross-tenant budget rollups (analysis, consolidation, overview, scope)
  web/        BudgetController, BudgetAllocationController, TenantBudgetController
```
Budget math lives in the backend (never the UI). `BudgetForecaster` reuses series
seasonality; `BudgetKeys` builds the stable budget-axis key.

### `common/` — shared utilities
```
common/exception/   14 exception types + GlobalExceptionHandler (maps exceptions → HTTP responses)
common/util/        JsonUtil, NumberUtil, StringUtil (helpers);
                    SqlDialect (DB-portable SQL), SqlSelectGuard (read-only SELECT enforcement),
                    SqlIdentifierValidator (whitelist identifiers), JoinConditionValidator
```
The `Sql*` utilities are the security backbone for the adapter-SQL feature.

### `config/` — Spring configuration & tenancy
```
config/
  SecurityConfig        route rules + JWT filter chain (/auth, /widgets permitAll; /admin ADMIN; …)
  TenantContext         holds the current tenant/connector/externalId per request (ThreadLocal)
  TenantFilter          reads X-Tenant-ID, populates TenantContext
  DataInitializer       seeds ONLY the admin tenant on first startup
  DataSourceConfig      the engine datasource
  AsyncConfig           thread pool for parallel tenant activation
  CorsConfig            CORS rules
  JacksonConfig         Jackson 3 ObjectMapper setup
  PaginationConfig      pagination caps
```

### `connector/` — ERP onboarding
```
connector/
  dto/ErpConnectorDTO           connector shape for API
  entity/ErpConnector           the connector table (connection, templates, widget key, mappings)
  enums/                        ConnectorStatus, ConnectorType
  repository/ErpConnectorRepository
  service/  ErpConnectorService (main), ErpConnectorDtoMapper, ErpConnectorFamilyService,
            ConnectorCsvSourceService (CSV sources), SchemaDiscoveryService (read ERP schema — dynamic SQL, hardened),
            PipelineTemplateService (connector→pipeline templates), JoinReconciliationService,
            ExternalTenantValidationService (verify tenant exists in source),
            WidgetConfigService (widget public key/config),
            SeriesProfiler* (SeriesProfilerService + Calculator/DataFetcher/GroupingCalculator/Math):
               the per-tenant "which grouping makes the best series" analyzer
  web/ErpConnectorController
```

### `dashboard/` — dashboard read models
```
dashboard/
  dto/         StatsDTO, TenantChartsDTO
  service/     AdminService (engine-wide stats), TenantDashboardService (per-tenant)
  web/         AdminStatsController, TenantStatsController
```

### `document/` — the generic document model
```
document/
  entity/Document        ONE table for every ingested record; record_type distinguishes them
  enums/DocumentStatus, enums/RecordType (INVOICE/COMMANDE/RECEPTION/CONTRACT/OTHER)
  dto/DocumentDTO
  mapper/DocumentMapper
  repository/DocumentRepository   (incl. cursor queries: max date, oldest provisional)
  service/DocumentService
  web/DocumentController, AdminDocumentController
```

### `engine/` — the ingestion + detection engine (the heart)
```
engine/adapter/     how raw rows are fetched from a source:
    DataSourceAdapter (interface), JdbcAdapter, CsvAdapter, ApiAdapter,
    JdbcQueryBuilder (builds the WHERE: status + date-window + incremental cursor),
    JdbcSelectPlan, AdapterContext, H2SqlWorkspace (stages CSV/API rows in H2 so adapter SQL runs uniformly)
engine/checks/      the detection rules (config-selected per pipeline):
    DetectionCheck (interface), AmountCheck, MissingDocumentCheck, SeasonalSpikeCheck (VOLUME), RhythmCheck
engine/executor/    PipelineExecutor (thin orchestrator over the steps), GenericPipelineRunExecutor
engine/join/        InMemoryJoiner, JoinEdgeParser (multi-table joins for CSV/API sources)
engine/normalizer/  DocumentNormalizer (raw row → typed Document; skip rules incl. date-window), NormalizationResult
engine/python/      the bridge to Python: DetectRequest/Response, SeriesComputeRequest/Response,
    PythonScriptRunner (spawns python), PythonScriptExtractor (unpacks scripts from the JAR at startup)
engine/record/      TypedRecordSupport (builds the group key / typed record from config)
engine/run/         the per-run collaborators:
    ImportCursorResolver (incremental cursor + provisional re-check),
    RunDocumentProcessor (status filter, provisional→final, dedup, resolve series),
    DeduplicationIndex, SeriesResolver (find/create the series for a doc),
    DocumentScorer (calls Python, applies learning gate, builds anomalies/alerts),
    DocumentFactory, GroupQualifier, MissingScanner + VolumeScanner (overdue / volume scans),
    ProvisionalReconciler, PostImportRescorer (re-score after a series build),
    RunContext, RunFinalizer (counts + advance cursor), RunLogFactory
```
This package is where import behavior lives — the date-window, "only new
documents", status changes, and dedup all pass through `engine/run/` + the
adapters. It is the package your test scenarios exercise most.

### `feedback/` — user feedback on alerts/anomalies
```
feedback/
  dto/FeedbackDTO, entity/Feedback, mapper/FeedbackMapper, repository/FeedbackRepository
  service/FeedbackService, web/FeedbackController + AdminFeedbackController
```

### `pipeline/` — pipeline lifecycle & config
```
pipeline/
  dto/            PipelineDTO, PipelineRunDTO, run-log/error DTOs, AutoPipelineRequest, settings-update
  dto/config/     PipelineConfigDTO (the big config: mappings, group-by, statuses, checks, recordType,
                  importStartDate/importEndDate, cursor), FieldMappingDTO, JoinConfigDTO, TableConfigDTO,
                  ScheduleConfigDTO, PipelineTemplateDTO, ExtraFieldDTO, Condition
  entity/         Pipeline (+ cursor fields), PipelineRun, PipelineRunLog
  enums/          PipelineKind, PipelineStatus, PipelineRunStatus, PipelineRunLogStatus, ScheduleMode, SourceType
  mapper/         PipelineMapper, PipelineRunMapper, PipelineRunLogMapper
  repository/     Pipeline / PipelineRun / PipelineRunLog repositories
  service/        PipelineService (facade) + collaborators: CrudService, ConfigService (incl. date validation),
                  DeletionService, DocumentService (manual add/check), DtoAssembler, PreviewService,
                  RunService (execute a run), AutomationService, SchedulerManager,
                  CleanupScheduler + NightlyReconcileScheduler (cron jobs)
  web/            PipelineController, AdminPipelineController, PipelineRunLogController
```

### `security/` — auth primitives
```
security/
  JwtService            issue/verify the app's user JWT
  AttributeEncryptor    encrypts sensitive DB columns (ENC: values, per-value salt)
  WidgetTokenService    verifies ERP-signed (RS256) widget tokens against the connector's public key
```

### `series/` — statistical series & detection results
```
series/
  dto/         SeriesDTO, AnomalyDTO, SeriesAnalysisDTO, MlSummaryDTO, build/confirm/config requests, AutoGroupingResultDTO
  entity/      Series (baseline: μ/σ/rhythm/seasonality/state), Anomaly (a detected deviation)
  enums/       SeriesState (LEARNING/READY/DORMANT), AnomalyType, AnomalyStatus, Severity
  mapper/      SeriesMapper, AnomalyMapper
  repository/  SeriesRepository, AnomalyRepository
  service/     SeriesService (facade: build/confirm) + collaborators: QueryService, StatsService,
               LifecycleService (state transitions), GroupingSupport, MonthlyBehaviorService,
               ForecastService, AnalysisService; DetectionService, AnomalyQueryService, MlSummaryService
  web/         SeriesController, AnomalyController
```

### `tenant/` — tenants, connections, activation
```
tenant/
  dto/         Tenant CRUD + ERP-connection + activation-job + charts + default-status DTOs
  entity/      Tenant, TenantErpConnection, TenantActivationJob, TenantActivationPipelineJob
  enums/       ActivationJobStatus
  mapper/      TenantMapper
  repository/  Tenant / TenantErpConnection / activation-job repositories
  service/     TenantService, AdminTenantErpConnectionService,
               TenantActivationService + Runner + Worker + StatusService (materialize pipelines per tenant)
  web/         TenantController, AdminTenantErpConnectionController, TenantErpConnectionController,
               TenantActivationController
```

### `widget/` — embeddable widget API
```
widget/web/WidgetApiController   public /widgets endpoints, authenticated by ERP-signed JWT
                                 (via security/WidgetTokenService). The old shared-key
                                 IntegrationController was removed — widget auth is JWT-only.
```

---

## 6. How to use this for test scenarios

For each feature you want to test, this guide tells you which files carry the
behavior. Example — "does CSV import respect the date window?": the path is
`engine/adapter/CsvAdapter` + `H2SqlWorkspace` (fetch) → `engine/normalizer/DocumentNormalizer`
(date-window skip) → `engine/run/RunDocumentProcessor` + `SeriesResolver` →
`engine/run/DocumentScorer` (detection). Knowing the files is how you design a
scenario that actually exercises the right code.

Next: feature-by-feature README files will go deeper on the *why* and the
business rules per feature; this document is the structural map they build on.
