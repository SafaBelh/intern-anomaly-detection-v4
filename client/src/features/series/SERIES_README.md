# Series Feature

## Role

The series feature lets users inspect statistical baselines created by pipelines. Series explain normal rhythm, amounts, seasonality, forecast, and detail data for a supplier, budget pointer, or configured grouping.

## Beginner Mental Model

A series is a normal-behavior profile. If a supplier usually sends one invoice per month around 10,000 EUR, that pattern becomes a series. Future documents are compared against the pattern.

## Main Flow

```mermaid
flowchart TD
  Pipeline[Pipeline builds series] --> Backend[Series endpoints]
  Backend --> View[SeriesView.jsx]
  View --> Components[seriesComponents.jsx]
  View --> Detail[SeriesDetailModal.jsx]
  Detail --> Forecast[SeriesForecastGrid.jsx]
  Detail --> Seasonality[SeriesSeasonalitySection.jsx]
```

## Folder Map

```txt
series/
  components/   Detail modal, forecast grid, seasonality, command drawer, shared view components
  pages/        Series route
  utils/        Series formatting and helper functions
```

## Important Files

| File | Responsibility |
|---|---|
| `pages/SeriesView.jsx` | Route-level list and selection screen. |
| `components/seriesComponents.jsx` | Shared cards/tables/primitives for the series UI. |
| `components/SeriesDetailModal.jsx` | Full detail modal for one series. |
| `components/SeriesForecastGrid.jsx` | Forecast display grid. |
| `components/SeriesSeasonalitySection.jsx` | Monthly/seasonality display. |
| `components/SeriesCommandDetailDrawer.jsx` | Detail drawer for command/order-style series. |
| `utils/seriesHelpers.js` | Formatting and derived helpers. |

## Key Concepts

| Concept | Meaning |
|---|---|
| `n` | Number of documents in the series. Low `n` means weak baseline. |
| `mu` | Average amount. |
| `sigma` | Dispersion around the average. |
| `cv` | Coefficient of variation: `sigma / mu`. High CV means unstable behavior. |
| Seasonality | Month-specific behavior. December may be naturally higher than February. |
| Forecast | Expected future values/rhythm computed from the baseline. |

## Illustrative Formula Example (Not Hardcoded)

The following formula and values are examples only. They explain series concepts; backend services own the real calculations.

```txt
mu = average(amounts)
sigma = standard deviation(amounts)
cv = sigma / mu
```

Illustrative values only:

```txt
Invoice amounts: 9,000, 10,000, 11,000
mu = 10,000
sigma is low
cv is low
Interpretation: supplier behavior is stable.
```

## Pitfalls

- Do not display a low-volume series as highly reliable. Low `n` should stay visible.
- Do not recompute backend forecast formulas in the UI.
- Do not hide seasonality context when a month-specific envelope exists.

## Verification

Run from the frontend project root, meaning the directory that contains the root frontend README:

```powershell
npm run build
npx eslint src
```

Manual check: open Series, select a stable and an unstable series, verify detail, forecast, and seasonality sections remain understandable.
