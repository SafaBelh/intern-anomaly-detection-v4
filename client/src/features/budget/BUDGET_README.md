# budget — le suivi budgétaire

## En bref

Chaque ligne de budget est une enveloppe. Les factures et les commandes de l'ERP la consomment. Cet écran compare l'alloué, le consommé et la prévision, avec des onglets d'analyse et un simulateur.

Les calculs sont faits par le backend. L'écran les met en forme.

## Schéma

```mermaid
flowchart LR
  C["Mapping budget<br/>du connecteur"] --> B["Backend budget"]
  D["Factures + commandes"] --> B
  B --> API["BudgetApi.js"] --> V["BudgetView.jsx"]
  V --> W["Indicateurs"]
  V --> T["Onglets ERP"]
  V --> S["Simulation"]
```

## Fichiers clés

| Fichier | Rôle |
|---|---|
| `api/BudgetApi.js` | Appels `/budget/connectors`, `/budget/series-analysis`, `/budget/analysis` |
| `pages/BudgetView.jsx` | La page |
| `pages/useBudgetViewModel.js` | Chargement, connecteur et onglet choisis |
| `components/analysis/BudgetWidgets.jsx` | Les indicateurs |
| `components/erpAnalysis/ErpAnalysisTabs.jsx` | Les onglets d'analyse |
| `components/panels/GlobalBudgetTable.jsx` | Le tableau principal |
| `components/panels/PointerDrawer.jsx` | Le détail d'une ligne de budget |
| `components/panels/SimulationPanel.jsx` | Le simulateur « et si… » |
| `utils/budgetHelpers.js` | Formats et petits calculs d'affichage |

## Comment ça marche

| Notion | En clair |
|---|---|
| Alloué | L'argent prévu pour la ligne |
| Consommé | Factures liquidées + commandes engagées |
| Pointeur | La clé de la ligne, par exemple `centre=30\|article=300` |
| Axe | Une partie du pointeur : `centre`, `article` |

Le connecteur relie les colonnes de l'ERP aux axes :

```txt
Facture : SERCBU=30, SERART=300      Budget : PTRCLE1=30, PTRCLE2=300
SERCBU, PTRCLE1 → centre            SERART, PTRCLE2 → article
Clé commune : centre=30|article=300
```

## Exemple

```txt
Alloué               152 000 EUR
Factures liquidées   123 713 EUR
Commandes engagées    20 000 EUR
Consommé             143 713 EUR
Disponible             8 287 EUR  (-5,45 %)
```

Documentation complète : [DOCUMENTATION/12-budget](../../../../DOCUMENTATION/12-budget/).
