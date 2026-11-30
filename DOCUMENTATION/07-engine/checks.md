# 07 — Les règles de détection (`engine/checks/`)

## En bref

Il y a 4 détections. Seule celle du **montant** passe par Python ; les trois autres sont en Java. Le contrôle des **doublons** se fait à l'import (voir [README](README.md)).

| Détection | Question | Calculée par | Score |
|---|---|---|---|
| `AMOUNT` | Le montant sort-il de la normale ? | Python (`detect.py`) | 60 → 100 |
| `RHYTHM_EXTRA` | Le document arrive-t-il trop tôt ? | Java `RhythmCheck` | 90 |
| `MISSING` | Un document attendu n'est-il pas arrivé ? | Java `MissingDocumentCheck` | 100 |
| `VOLUME_SPIKE` | Y a-t-il beaucoup plus de factures que les années précédentes ? | Java `SeasonalSpikeCheck` | selon le z-score |

Les contrôles actifs se règlent par pipeline (`enabledChecks`) ; une liste vide active tout.

## 1. Montant — `AMOUNT`

```mermaid
flowchart LR
  subgraph B["Exemple : μ = 1000, tolérance 10 %"]
    MIN["min = 900"] --- MU["μ = 1000"] --- MAX["max = 1100"]
  end
  A1["950 → dans la bande → 0"] --> OK["normal"]
  A3["1144 → 60 + 44/100 × 25 = 71"] --> AL["ALERTE"]
  A4["1300 → 110 → plafonné à 100"] --> CR["CRITIQUE"]
```

- Bande normale : `μ × (1 ± tolérance)`. Tolérance par défaut : 10 %.
- Dans la bande → score 0.
- Au-dessus : `score = min(100, 60 + (montant − max) / (μ × tolérance) × 25)`.
- Gravité : `> 85` CRITIQUE, `> 60` ALERTE.
- **Saisonnalité** : si la série est saisonnière, on compare au μ **du mois** (ex. décembre) au lieu du μ global.

## 2. Arrivé trop tôt — `RHYTHM_EXTRA`

```mermaid
flowchart LR
  D1["1 janv.<br/>référence"] -->|"30 j ✓"| D2["31 janv.<br/>nouvelle référence"]
  D2 -->|"2 j ✗"| D3["2 févr.<br/>en trop"]
  D2 -->|"4 j ✗"| D4["4 févr.<br/>en trop"]
  D2 -->|"29 j ✓"| D5["1er mars<br/>nouvelle référence"]
```

- Écart minimum accepté = écart médian − tolérance en jours (ex. 30 − 10 = 20 jours).
- Un document trop proche du précédent est « en trop ». La référence reste sur le dernier document normal, donc une rafale de factures est bien repérée en entier.
- Un doublon exact (même groupe, montant et date) n'est pas compté.

## 3. Document manquant — `MISSING`

```mermaid
gantt
  title Échéance = dernier reçu + écart médian + tolérance
  dateFormat YYYY-MM-DD
  axisFormat %d %b
  section Série mensuelle (30 j, tolérance 10 j)
  Dernier reçu          :milestone, a, 2026-05-01, 0d
  Attendu               :done, b, 2026-05-01, 30d
  Marge                 :active, d, 2026-05-31, 10d
  Échéance              :crit, milestone, e, 2026-06-10, 0d
```

- Après l'échéance, sans nouveau document → anomalie « Facture manquante : attendue vers le … ».
- Une série sans rythme connu (encore `LEARNING`) ne déclenche pas cette règle.
- `MissingScanner` parcourt toutes les séries à chaque exécution.

## 4. Pic de volume — `VOLUME_SPIKE`

- Compare une période à **la même période des années précédentes** (mars 2026 contre mars 2025 et 2024).
- Deux signaux : le nombre de factures et le montant total. Alerte si l'un des deux est plus haut avec un z-score ≥ 2.
- Il faut au moins 2 années précédentes.
- Gravité : z ≥ 4 → CRITIQUE, sinon ALERTE.

## À retenir

- Toutes les règles donnent un score ≥ 60, donc chaque anomalie trouvée peut devenir une alerte ; c'est la règle anti-doublon des alertes qui évite les répétitions (voir [10](../10-alert/)).
- Les valeurs de référence (μ, σ, écart médian, saisonnalité, état `READY`) viennent de la série (voir [09](../09-series/)).
- Un rejet par l'utilisateur élargit la tolérance de la série (voir [11](../11-feedback/)).
