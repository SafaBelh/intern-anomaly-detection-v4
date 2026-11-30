# 09 — Série (`series/`)

## En bref

Une **série** est un groupe de documents comparables (par exemple « les factures du centre C1 pour l'article A1 »), résumé en un petit profil : un montant moyen, une dispersion, un rythme. Chaque document est noté **par rapport à sa série**. Une série peut changer dans le temps : un rejet de l'utilisateur élargit sa tolérance.

## Schéma

```mermaid
flowchart LR
  subgraph id["Identité"]
    A["group_key · group_label<br/>group_cols · group_key_extras"]
  end
  subgraph learned["Profil appris"]
    B["n · mu · sigma · cv<br/>median_gap_days · last_date<br/>monthly_mu · use_seasonality"]
  end
  subgraph policy["Réglage du score"]
    C["tolerance_pct = 10 %<br/>tolerance_days = 10<br/>state · active"]
  end
```

```mermaid
stateDiagram-v2
  [*] --> LEARNING: moins de 3 documents
  LEARNING --> READY: 3 documents ou plus
  READY --> DORMANT: aucun document depuis 3 ans
```

## Fichiers clés

| Fichier | Rôle |
|---|---|
| [`entity/Series.java`](../../server/java-backend/src/main/java/com/anomaly/detection/series/entity/Series.java) | La série et son profil |
| [`service/SeriesService.java`](../../server/java-backend/src/main/java/com/anomaly/detection/series/service/SeriesService.java) | Point d'entrée |
| [`service/SeriesStatsService.java`](../../server/java-backend/src/main/java/com/anomaly/detection/series/service/SeriesStatsService.java) | Calcul des statistiques, choix automatique du regroupement |
| [`service/SeriesLifecycleService.java`](../../server/java-backend/src/main/java/com/anomaly/detection/series/service/SeriesLifecycleService.java) | `confirm` : enregistre les séries |
| [`service/SeriesQueryService.java`](../../server/java-backend/src/main/java/com/anomaly/detection/series/service/SeriesQueryService.java) | Trouver la série d'un document, listes |
| [`service/DetectionService.java`](../../server/java-backend/src/main/java/com/anomaly/detection/series/service/DetectionService.java) | Série + document → requête de score pour Python |
| `SeriesForecastService`, `SeriesMonthlyBehaviorService`, `MlSummaryService` | Prévisions, comportement mensuel, résumé statistique |

## Comment ça marche

**Les statistiques** (calculées par `compute_series.py`)

| Valeur | Calcul |
|---|---|
| `mu` | moyenne des montants |
| `sigma` | écart-type d'échantillon (divisé par n − 1) |
| `cv` | sigma / mu : la stabilité des montants |
| `median_gap_days` | médiane des écarts entre deux documents : le rythme |
| `monthly_mu` | moyenne par mois, utilisée si la série est saisonnière |

- Calculées sur les documents **définitifs** s'il y en a, sinon sur tous les documents non ignorés.
- Les documents marqués bruit ou ignorés ne comptent pas.

**Le score** — `DetectionService` envoie à Python le montant et la date du document, et tout le reste vient de la série : `mu`, `sigma`, tolérances, rythme, saisonnalité. Une série inactive n'est pas notée.

**Retrouver la série d'un document** — il faut que `group_key` **et** les dimensions en plus (`group_key_extras`) correspondent exactement. Le serveur reconstruit toujours ces valeurs de la même façon qu'à l'import.

**Choisir le regroupement**
- Configuré par l'admin (`groupBy` du connecteur, ou réglage propre au tenant) : il est utilisé tel quel.
- Sinon, `autoSelectBestGrouping` compare deux options (clé seule, ou clé + libellé) et prend celle qui a la plus petite pénalité : `CV moyen × 100 + séries signalées × 5 + bruit`. Le résultat est expliqué en français.
- Pour explorer d'autres combinaisons avant le déploiement : le profileur du connecteur (voir [05](../05-connector/)).

**Valider les séries** (`confirm`)
1. Calcule les séries à partir des documents importés.
2. Remplace les séries du pipeline par les nouvelles (si le calcul n'est pas vide).
3. Rattache les documents, marque le bruit et les documents ignorés à la main.
4. Les tolérances repartent de la valeur du pipeline (10 % / 10 jours par défaut).

**Widgets** — en session widget, on ne voit que les séries du connecteur et de l'`externalId` du jeton.

**Routes** (`/api/pipelines/{pipelineId}/series`)

| Route | Rôle |
|---|---|
| `POST /build/fresh` | Aperçu des séries pour un regroupement |
| `POST /auto-select` · `/auto-confirm` | Choix automatique, puis validation |
| `PUT /{seriesId}/config` | Régler la tolérance, les prévisions, activer / désactiver |
| `GET /` · `/{seriesId}` | Lister (3 documents minimum) / détail |
| `GET /{seriesId}/forecast` · `/monthly-behavior` | Prévisions, comportement mensuel |
