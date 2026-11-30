# budget — allocations, consommation, analyse, simulation

## Ce que fait ce module

`budget` répond à la question : « pour chaque ligne budgétaire, combien est alloué, engagé, facturé, et combien reste disponible ? »

Il enregistre les **allocations**, calcule la **consommation** (engagé = commandes ouvertes, liquidé = factures définitives) en rapprochant les documents par la clé d'axe budget, et propose l'**analyse** par série et par pipeline, les **suggestions automatiques** de budget, la **simulation** (« et si ? ») et les écrans budget du tenant. Tous les calculs se font côté serveur : l'interface affiche seulement les résultats.

```mermaid
flowchart LR
  alloc[("Allocations A")] --> calc["BudgetService / analyse"]
  docs["Documents : COMMANDE = engagé · INVOICE = liquidé"] --> calc
  calc --> views["/budget/... · /pipelines/{id}/.../budget"]
  views --> UI["écrans budget · widgets"]
```

## Endpoints

Tous sous `/api`, limités au tenant.

### `BudgetController` — `/pipelines/{pipelineId}` (budgets des séries et du pipeline)

| Méthode | Chemin | Paramètres | Renvoie | Rôle |
|---|---|---|---|---|
| GET | `.../series/{seriesId}/budget` | `year` | `BudgetDTO` | Le détail budget d'une série pour une année. |
| POST | `.../series/{seriesId}/budget/refresh` | `year` | `Map` | Relance le contrôle des alertes budget d'une série. |
| POST | `.../budget/refresh` | `year` | `Map` | Relance le contrôle pour toutes les séries (par lots). |
| GET | `.../series/{seriesId}/budget/automatic` | — | `AutomaticBudgetResponse` | Budget proposé à partir de l'historique. |
| POST | `.../series/{seriesId}/budget/automatic/apply` | — | `AutomaticBudgetResponse` | Applique la proposition. |
| POST | `.../series/{seriesId}/budget/simulate` | `annualBudget`, `year` | `BudgetSimulationDTO` | Simulation pour une série. |
| POST | `.../budget/simulate` | `annualBudget`, `year` | `List<BudgetSimulationDTO>` | Simulation pour toutes les séries. |
| POST | `.../budget/recalculate-all` | `year` | `List<BudgetRecalculationResponse>` | Recalcule tous les budgets. |

### `BudgetAllocationController` — `/budget/allocations`

| Méthode | Chemin | Paramètres / Corps | Renvoie | Rôle |
|---|---|---|---|---|
| GET | `/api/budget/allocations` | `connectorId`, `fiscalYear` | `List<BudgetAllocationDTO>` | Liste les allocations. |
| PUT | `/api/budget/allocations` | `connectorId`, `fiscalYear`, liste en corps | `List<BudgetAllocationDTO>` | Remplace les allocations d'une année. |

### `TenantBudgetController` — `/budget`

| Méthode | Chemin | Paramètres | Renvoie | Rôle |
|---|---|---|---|---|
| GET | `/api/budget/series-analysis` | `pipelineType`, `year` | `List<SeriesAnalysisDTO>` | Analyse budget des séries. |
| POST | `/api/budget/manual-analysis` | `pipelineType`, `year`, budgets en corps | `List<SeriesAnalysisDTO>` | Analyse avec des budgets saisis à la main. |
| GET | `/api/budget/connectors` | — | `Map` | Les connecteurs du tenant qui ont un budget. |
| GET | `/api/budget/analysis` | `targetDate`, `connectorId`, `mode` | `Map` | Analyse budget de l'ERP. |
| GET | `/api/budget/overview` | `targetDate` | `Map` | Vue d'ensemble sur tous les connecteurs. |
| GET | `/api/budget/suivi` | `targetDate`, `connectorId`, `mode` | `Map` | Suivi budgétaire. |
| GET/PUT | `/api/budget/template` | `connectorId` | `BudgetTemplateDTO` | Lit / enregistre le modèle budget du tenant. |

## La formule du budget (dans `service/shared` + `service/core`)

```
A  = alloué          Eo = commandes ouvertes     Ef = commandes définitives / livrées
L  = liquidé (factures définitives)              Fc = factures en cours
restantRéel        = A − L
engagementRetenu   = max(Eo + Ef, L + Fc)     # le max() évite de compter deux fois une commande devenue facture
disponibleProjeté  = A − engagementRetenu
```

## Fonctions importantes

| Fonction | Rôle |
|---|---|
| `BudgetService.getBudgetDetails(seriesId, year)` | Le détail budget d'une série. |
| `BudgetService.refreshAllBudgetsBatched / computeAndDisplayAllBudgets` | Recalcul par lots + contrôle des alertes. |
| `BudgetAllocationService.list / replace` | Lecture / remplacement des allocations par tenant, connecteur et année. |
| `AutomaticBudgetService.getAutomaticBudgetCalculation / applyAutomaticBudget` | Proposition de budget à partir de l'historique. |
| `BudgetSimulationService.simulateSingleSeries / simulateAllSeries` | Les simulations. |
| `ErpConnectorService.budgetAnalysisForTenant / budgetOverview / budgetSuiviForTenant` | Les vues budget de l'ERP pour le tenant. |
| `BudgetForecaster · BudgetFormulaEvaluator · BudgetKeys` | Les calculs partagés : prévision, formule, clé d'axe budget. |

## Fichiers

```txt
budget/
  dto/ (13 DTO), entity/BudgetAllocation, repository/
  service/allocation · analysis · config · core · preview · shared · simulation · tenant
  web/BudgetController, BudgetAllocationController, TenantBudgetController
```

Documentation complète : [DOCUMENTATION/12-budget](../../../../../../../../../DOCUMENTATION/12-budget/) (les onglets sont expliqués dans [onglets.md](../../../../../../../../../DOCUMENTATION/12-budget/onglets.md)).
