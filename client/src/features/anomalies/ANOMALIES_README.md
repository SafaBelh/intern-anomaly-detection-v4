# anomalies — l'écran des anomalies

## En bref

Une anomalie est un document qui sort de la normale de sa série. Cet écran liste les anomalies, montre le détail d'une anomalie et la distribution des montants de sa série.

Une anomalie n'est pas forcément une erreur : c'est un document qui mérite un regard.

## Schéma

```mermaid
flowchart LR
  API["AnomaliesApi.js"] --> V["AnomaliesView.jsx"]
  V --> L["AnomalyList.jsx"]
  V --> D["AnomalyDetailPanel.jsx"]
  D --> DI["GET /anomalies/{id}/distribution"]
```

## Fichiers clés

| Fichier | Rôle |
|---|---|
| `api/AnomaliesApi.js` | Appels `/anomalies`, `/anomalies/aggregate`, `/anomalies/{id}/distribution` |
| `pages/AnomaliesView.jsx` | La page : filtres, sélection, mise en page |
| `pages/AnomalyList.jsx` | La liste des anomalies |
| `pages/AnomalyDetailPanel.jsx` | Le détail : contexte, distribution, décision |
| `pages/anomalyViewUtils.js` | Libellés, scores, formats |

## Comment ça marche

| Notion | En clair |
|---|---|
| Score | À quel point le document est inhabituel (calculé par le backend) |
| Distribution | Les montants normaux de la série, pour comparer |
| Agrégat | Les compteurs par type et statut (`/anomalies/aggregate`) |

- Toutes les anomalies sont enregistrées. Seules les plus sérieuses deviennent des alertes (voir `alerts`).
- La distribution se charge seulement pour l'anomalie ouverte.

## Exemple

```txt
Facture habituelle du fournisseur : ~9 500 EUR
Facture reçue : 38 200 EUR · tolérance : 20 %
→ hors plage → anomalie
```

Documentation complète : [DOCUMENTATION/07-engine](../../../../DOCUMENTATION/07-engine/).
