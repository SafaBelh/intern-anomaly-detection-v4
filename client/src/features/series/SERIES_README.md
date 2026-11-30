# series — les séries et leur profil

## En bref

Une série est le profil « normal » d'un groupe de documents : son rythme, son montant moyen, sa saisonnalité. Cet écran liste les séries et ouvre le détail de chacune.

## Schéma

```mermaid
flowchart LR
  P["Le pipeline<br/>construit les séries"] --> V["SeriesView.jsx"]
  V --> D["SeriesDetailModal.jsx"]
  D --> F["SeriesForecastGrid.jsx"]
  D --> S["SeriesSeasonalitySection.jsx"]
```

## Fichiers clés

| Fichier | Rôle |
|---|---|
| `pages/SeriesView.jsx` | La liste des séries |
| `components/seriesComponents.jsx` | Cartes et tableaux communs |
| `components/SeriesDetailModal.jsx` | Le détail d'une série |
| `components/SeriesForecastGrid.jsx` | Les prévisions |
| `components/SeriesSeasonalitySection.jsx` | La saisonnalité par mois |
| `components/SeriesCommandDetailDrawer.jsx` | Le détail d'une série de commandes |
| `utils/seriesHelpers.js` | Formats et petits calculs d'affichage |

## Comment ça marche

| Valeur | En clair |
|---|---|
| `n` | Nombre de documents. Petit `n` = profil encore faible |
| `mu` | Montant moyen |
| `sigma` | Dispersion autour de la moyenne |
| `cv` | `sigma / mu`. Grand `cv` = montants très variables |
| Saisonnalité | Un comportement par mois (décembre peut être plus haut) |

Les prévisions sont calculées par le backend.

## Exemple

```txt
Fournisseur télécom : 1 facture par mois, vers le 27, ~10 000 EUR
→ n = 24 · mu = 10 050 · cv = 4 %
→ une facture de 10 300 EUR le 28 est normale
```

Documentation complète : [DOCUMENTATION/09-series](../../../../DOCUMENTATION/09-series/).
