# 12 — Budget (`budget/`)

## En bref

Le module budget compare ce qui a été **alloué** (le budget voté) à ce qui est **engagé** (commandes) et **liquidé** (factures payées), puis projette jusqu'à la fin de l'exercice. Tout se calcule **par pointeur** : un couple centre de coût × article (ex. `C30 · A300`). Le détail de chaque onglet de l'écran est dans [`onglets.md`](onglets.md).

## L'idée principale

```mermaid
flowchart LR
  subgraph stored["STOCKÉ — ai_budget_allocations"]
    A["Alloué<br/>par pointeur et par exercice"]
  end
  subgraph derived["CALCULÉ — à chaque requête"]
    C["Consommé<br/>= somme des documents de la période"]
    P["Projeté<br/>= rythme actuel prolongé"]
  end
  A --> ANA["Analyse<br/>alloué vs consommé vs projeté"]
  C --> ANA
  P --> ANA
```

Seule l'allocation est enregistrée. La consommation est recalculée à partir des documents ([08](../08-document/)) à chaque affichage.

## Fichiers clés

| Dossier (`budget/service/`) | Rôle |
|---|---|
| `allocation/` | Importer les lignes de budget de l'ERP → `BudgetAllocation` |
| `config/` | Le modèle de budget du connecteur (mapping, exercice) |
| `core/` | Consommation à partir des documents, détail, alertes budget |
| `shared/` | `BudgetForecaster` (projection), `BudgetFormulaEvaluator` (formule du restant), `BudgetKeys` |
| `analysis/` | Comparaison alloué / consommé / projeté (`BudgetAnalysisCalculator`) |
| `preview/` | `BudgetPreviewContextLoader` : période, date cible, allocations |
| `simulation/` | Scénarios « et si… » |
| `tenant/` | Consolidation de plusieurs connecteurs |

## Comment ça marche

**Les 5 montants d'un pointeur**

| Montant | Symbole | Ce que c'est | Exemple de statut |
|---|---|---|---|
| Alloué | A | l'enveloppe de l'exercice | — |
| Engagé ouvert | Eo | commande validée, pas encore livrée | `EN_COURS` |
| Engagé livré | Ef | commande livrée, pas encore facturée | `LIVRE` |
| Facture en cours | Fc | facture reçue, pas encore comptabilisée | `BROUILLON` |
| Liquidé | L | facture comptabilisée : la vraie dépense | `COMPTABILISE` |

**Les formules**

$$\text{Engagement retenu} = \max(E_o + E_f,\ L + F_c)$$

$$\text{Disponible projeté} = A - \text{Engagement retenu} \qquad \text{Restant} = A - L$$

> En clair : une même dépense passe d'abord par la commande, puis par la facture. Le `max` garde le côté le plus avancé, pour ne jamais compter deux fois le même euro.

**L'import des allocations**
- Lu dans la table budget de l'ERP, filtré sur l'`externalId` du tenant.
- Les lignes sont regroupées par `axe | exercice` et **additionnées** (beaucoup de lignes source peuvent donner quelques pointeurs).
- Réimporter met à jour les allocations sans les dupliquer.
- L'exercice vient du `dateMode` de la source : `YEAR_COLUMN` (colonne année), `DATE_COLUMN`, `START_END_COLUMNS`, ou `NO_DATE` (année en cours). Le mois de début d'exercice est réglable (`fiscalYearStartMonth`).
- Sans axe configuré, tout va dans un seul budget `GLOBAL`.

**Les dates de l'analyse**

| Date | Règle |
|---|---|
| Ancre | la date cible choisie ; sinon la date du dernier document ; sinon le 1er jour du dernier exercice alloué |
| Période | l'exercice qui contient l'ancre |
| `consumedUntil` | la plus proche entre aujourd'hui et la date cible, dans la période |

**La projection** — `consommé / jours écoulés × jours jusqu'à la cible`, plus une version avec saisonnalité. Deux horizons : la date cible et la fin d'exercice.

**Les statuts**

| Statut | Règle |
|---|---|
| Dépassé | restant < 0 ou disponible projeté < 0 |
| Attention | taux `L / A` ≥ seuil jaune (75 % par défaut) |
| OK | sinon |
| Dépassement prévu | la projection en fin d'exercice dépasse l'alloué |

Quatre indicateurs précisent le type : dépassement réel, dépassement d'engagement, dépassement projeté, dépassement projeté en fin d'exercice. Les dépassements créent des alertes `BUDGET_MONTHLY_OVERRUN` / `BUDGET_ANNUAL_OVERRUN` ([10](../10-alert/)).

**La formule du restant** est réglable dans le modèle : certains tenants ne comptent que le liquidé, d'autres liquidé + engagé.

**Routes**

| Route | Rôle |
|---|---|
| `GET /api/budget/connectors` | Connecteurs avec budget |
| `GET /api/budget/analysis` | Contenu principal de l'écran budget |
| `GET /api/budget/series-analysis?pipelineType=FACTURE` / `COMMANDE` | Analyse par série |
| `GET` / `PUT /api/budget/allocations` | Lire / remplacer les allocations d'une année |
| `/api/pipelines/{id}/…` | Budget d'une série, rafraîchir, simuler, recalculer |
