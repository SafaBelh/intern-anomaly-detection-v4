# 12 — L'écran Budget & Prévisions, onglet par onglet

Chaque onglet est une vue sur les **5 montants par pointeur** (voir [README](README.md)) : Alloué (A), Engagé ouvert (Eo), Engagé livré (Ef), Facture en cours (Fc), Liquidé (L). Les exemples viennent du jeu de données **GroundTruth**, exercice **2025** (référence : [GROUND_TRUTH.md](../../server/java-backend/DataTest/GroundTruth/GROUND_TRUTH.md), § 9).

## Les chiffres GroundTruth 2025

| Pointeur | Alloué | Engagé livré (Ef) | Liquidé (L) | Restant (A − L) | Taux (L / A) |
|---|---:|---:|---:|---:|---:|
| C10 · A100 Loyer | 65 000 | — | 59 820 | 5 180 | 92 % |
| C20 · A200 Électricité | 30 000 | 24 603 | 24 603 | 5 397 | 82 % |
| C10 · A300 Fournitures | 9 000 | — | 7 790 | 1 210 | 87 % |
| **C30 · A300 Fournitures** | **5 000** | — | **8 620** | **−3 620** | **172 %** |
| C30 · A400 Maintenance | 11 000 | — | 9 000 | 2 000 | 82 % |
| C40 · A500 Conseil | 32 000 | 13 880 | 13 880 | 18 120 | 43 % |
| **Total** | **152 000** | **38 483** | **123 713** | **28 287** | 81 % |

- **C30 · A300** est en dépassement réel (172 %), **C40 · A500** est sous-consommé : le jeu de données montre toute la gamme des états.
- Statuts : factures `COMPTABILISE` / `COMPTABILISE_CMD` = liquidé, `BROUILLON` = facture en cours ; commandes `LIVRE` = engagé livré, `EN_COURS` = engagé ouvert.
- En 2026, GroundTruth ajoute une facture de loyer `BROUILLON` : elle apparaît dans « Facture en cours ».

---

## 1. Suivi budgétaire

La vue principale de pilotage.

- **KPI du haut** : Alloué (Σ A), Liquidé (Σ L), Facture en cours (Σ Fc), Engagé (Σ E), Disponible projeté.
- **Graphe mensuel** : barres = dépense réelle du mois (liquidé + engagé) ; courbe orange = trajectoire prévue.
- **Tableau par pointeur** : Alloué · Consommé (= L) · Restant (A − L) · Taux (L / A) · Projeté · Seuil (date d'épuisement) · Statut.

> **Pourquoi le disponible n'est pas simplement « Alloué − Liquidé » ?** Parce qu'il tient aussi compte des commandes pas encore facturées, avec la règle du `max` : on voit un dépassement dès que les commandes dépassent le budget, sans attendre les factures.

## 2. Alertes

Une carte par pointeur en danger, avec trois types possibles :
1. **Dépassement réel** : liquidé > alloué (`A − L < 0`).
2. **Dépassement d'engagement** : les commandes valides dépassent l'alloué.
3. **Dépassement prévu** : au rythme actuel, l'alloué sera dépassé avant la fin de l'exercice.

> **Exemple GroundTruth : C30 · A300 à −3 620 €.** L'alloué est de 5 000 €, les factures comptabilisées font 8 620 €. Taux de 172 %, donc dépassement réel de −3 620 €.

Chaque carte rappelle : Consommé, Budget, Facture en cours, Engagé, Projeté, Restant, Disponible projeté. Une carte peut aussi signaler un **rythme anormal** : `liquidé réel à date > attendu à date × (1 + tolérance)`.

## 3. Engagé

Le suivi des **commandes** : engagé sur l'exercice, attendu à date selon la saisonnalité, projection en fin d'année. L'attendu à date vient de l'historique ; sans historique suffisant, c'est l'allocation répartie au prorata de l'année écoulée, et le rythme est marqué « Hist. insuffisant ».

> **Pourquoi « Engagé » affiche 38 483 € alors que la Synthèse globale retient 123 713 € ?** L'onglet Engagé montre la valeur des commandes (24 603 + 13 880 = 38 483 €). Dans la synthèse, les factures (123 713 €) sont plus élevées que les commandes. Avec la règle du `max`, la synthèse retient donc `max(38 483, 123 713) = 123 713 €`.

## 4. Facture en cours

Les factures reçues mais pas encore comptabilisées (Fc, statut `BROUILLON`). Ça montre ce qui va tomber à court terme. En 2025, GroundTruth n'en a pas (0 €) ; en 2026, la facture de loyer `BROUILLON` apparaît ici.

## 5. Liquidé

Uniquement les dépenses réellement payées (L, factures `COMPTABILISE`). Compare la vitesse de dépense à l'historique et signale les pointeurs qui dépensent trop vite. Le détail d'un pointeur montre le rythme mensuel, la saisonnalité des années précédentes et les dernières factures.

## 6. Synthèse globale

Le bilan sans double comptage, par pointeur et au total :
- `Restant = Alloué − Liquidé`
- `Disponible projeté = Alloué − max(Engagé, Facturé)`

Sur GroundTruth 2025 : `152 000 − max(38 483, 123 713) = 28 287 €`.

Colonnes : Alloué · Engagé ouvert · Facture en cours · Liquidé · Restant · Disponible projeté · Taux · Statut actuel (`OK`, `Attention`, `Dépassé`) · Statut prévu (`À surveiller`, `Dépassement prévu`).

## 7. Prévisions

La projection jusqu'à la fin de l'exercice : trajectoire linéaire et trajectoire avec saisonnalité. L'onglet donne la **date d'épuisement** de chaque pointeur (le jour où la dépense cumulée atteint l'alloué) et liste les pointeurs dont la projection dépasse l'enveloppe.

## 8. Analyse budget facture

L'analyse **par série de factures** (centre × article), à partir de l'historique.

> **Exemple GroundTruth : C30 · A300.**
> - **Budget auto (8 620 €) et alloué (5 000 €)** : par défaut, l'onglet prend comme budget le total des factures de la série. Le champ *Budget annuel* est modifiable : taper `5000` pour comparer au budget voté.
> - **Rythme plat** = budget / 12 = 8 620 / 12 ≈ **718 €/mois**.
> - **Attendu (saison)** ≈ **2 200 €/mois** sur les mois chargés : la prévision calculée sur l'historique sait que ce poste coûte plus cher à cette période (+206 % par rapport au rythme plat).
> - **Réalisé** : il suit l'exercice choisi. Pour voir 2025, choisir l'exercice 2025.

## 9. Analyse budget commande

Même chose côté commandes : total commandé, budget alloué, projection fin d'année, dépassement. La **heatmap** montre l'intensité des commandes mois par mois (rouge = année en cours, bleu = moyenne historique), pratique pour repérer les pics d'achat.

## 10. Simulation budget

L'onglet « et si… » : on choisit une série et un budget annuel fictif (par exemple 7 000 € au lieu de 5 000 € pour C30 · A300). Le budget est réparti par mois selon la saisonnalité ; l'écran liste les **mois de vigilance** et dit si la projection reste dans le budget.
