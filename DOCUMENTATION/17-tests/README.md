# 17 — Tester le score d'une facture en direct

## En bref

Pour vérifier la détection rapidement, on crée une facture à la main dans l'**Explorateur** (`/explorer`) et on regarde son score. On teste trois cas : une facture normale, une anomalie légère, une grosse anomalie. Les mêmes valeurs marchent dans le widget de score ([14](../14-widget/demo.md)).

## Schéma

```mermaid
flowchart LR
  F["Explorateur<br/>+ Facture"] --> S["Vérifier le score"]
  S --> R{"montant dans<br/>la bande normale ?"}
  R -->|oui| OK["score 0 · OK"]
  R -->|"un peu au-dessus"| AL["score 61–85 · ALERTE 🟠"]
  R -->|"très au-dessus"| CR["score > 85 · CRITIQUE 🔴"]
```

## La formule

- Bande normale : `[μ × (1 − tolérance), μ × (1 + tolérance)]`, tolérance 10 % par défaut. `μ` = montant moyen de la série (`reference_mu`).
- Dans la bande → score **0**.
- Au-dessus :

$$\text{Score} = \min\left(100,\ 60 + \frac{\text{montant} - \max}{\mu \times \text{tolérance}} \times 25\right)$$

| Score | Statut |
|---|---|
| ≤ 60 | OK |
| 61 à 85 | ALERTE 🟠 |
| > 85 | CRITIQUE 🔴 |

## Test 1 : pipeline `groundtruth - facture`

Sur `http://localhost:5173/explorer`, cliquer sur **`+ Facture`** et choisir `groundtruth - facture`.

| Champ | Normale | ALERTE | CRITIQUE |
|---|---|---|---|
| Montant (€) | `5000.00` | `5800.00` | `7000.00` |
| Date | `01/09/2026` | `01/09/2026` | `01/09/2026` |
| Statut | `COMPTABILISE` | `COMPTABILISE` | `COMPTABILISE` |
| centre | `C10` | `C10` | `C10` |
| article | `A100` | `A100` | `A100` |
| fournisseur | `Foncia SA` | `Foncia SA` | `Foncia SA` |
| division | `Operations` | `Operations` | `Operations` |
| famille | `Immobilier` | `Immobilier` | `Immobilier` |
| catégorie fournisseur | `Immobilier` | `Immobilier` | `Immobilier` |
| Référence | `FAC-TEST-OK-001` | `FAC-TEST-ALT-001` | `FAC-TEST-CRT-001` |

Résultats avec **Vérifier le score** :
- 5 000 € → score **0**, OK
- 5 800 € → score **75**, ALERTE 🟠 (≈ +16 %)
- 7 000 € → score **100**, CRITIQUE 🔴 (≈ +40 %)

## Test 2 : pipeline `askgo - facture`

Série AskGo : μ = 2 073,57 €, tolérance 10 %, bande **1 866,21 € → 2 280,93 €**.

| Champ | Valeur |
|---|---|
| Centre (CBU / `sercbu`) | `-939524091` |
| Article (`serart`) | `810295299` |
| Date | `15/06/2025` |
| Statut | `COMPTABILISE` |

| Montant | Résultat |
|---|---|
| 2 100 € | score **0**, OK (dans la bande) |
| 2 400 € | score **≈ 74**, ALERTE 🟠 (seulement +15 %) |
| 3 000 € | score **100**, CRITIQUE 🔴 |

## À noter

- Bien taper `centre` et `article` : avec une autre valeur, la facture est rattachée à une autre série.
- Éviter 2 488 € sur AskGo : c'est pile la limite de 85, l'arrondi peut donner ALERTE ou CRITIQUE.
- **Vérifier le score** n'enregistre rien ; **Confirmer** enregistre la facture (et crée l'anomalie et l'alerte si besoin).
