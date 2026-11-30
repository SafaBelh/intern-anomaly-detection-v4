# engine/record — les outils d'identité (à partir de la config et de la ligne)

## Ce que fait ce sous-dossier

Une seule classe, `TypedRecordSupport`, transforme une ligne brute + la config du pipeline en **notions d'identité** utilisées par le moteur : la clé de groupe (l'identité d'une série), le libellé du groupe, la clé d'axe budget (le pointeur budget) et les champs en plus des commandes. Elle contient aussi les outils qui retrouvent les colonnes, quelle que soit la façon dont la source les nomme.

Elle est utilisée par [DocumentNormalizer](../normalizer/NORMALIZER_README.md) pour construire chaque `DocumentDTO`, et partout où il faut reconstruire la même identité à partir de `extraData`.

## Pourquoi elle existe

Une même dimension peut avoir des noms différents selon les tables (`sercbu`, `centre`, `facture.centre`, `ptrcle1`…). En la centralisant ici, la clé de groupe est construite **exactement de la même façon** à chaque fois : c'est ce qui permet de retrouver la bonne série et de dédoublonner.

## Ce qu'elle produit

| Notion | Fonction | Forme |
|---|---|---|
| Clé de groupe (identité de la série) | `buildConfiguredGroupKey` | `libellé=valeur\|libellé=valeur` |
| Libellé du groupe (affichage) | `buildConfiguredGroupLabel` | `valeur · valeur` |
| Clé d'axe budget (pointeur) | `buildBudgetAxisKey` | pointeur assemblé par `BudgetKeys.join` |
| Champs en plus des commandes | `orderExtraFields` | `{alias → valeur}` pour les `COMMANDE` |

Des exemples complets sont dans la [doc du normaliseur](../normalizer/NORMALIZER_README.md).

## Les outils de recherche de colonnes

| Fonction | Rôle |
|---|---|
| `caseInsensitiveView(row)` | Accès aux colonnes sans tenir compte de la casse (`Amount` = `amount`). |
| `resolveGroupValue(row, col)` | Cherche `col`, puis la partie après le dernier `.` (`facture.centre` → `centre`). |
| `resolve(row, aliasCanonique, colonneMappée)` | Recherche en deux temps : l'alias canonique de l'adaptateur, puis la colonne mappée (et sa fin après le point). |
| `configuredGroupCols(config)` | Les colonnes de regroupement effectives (`groupByCols` → `groupCols`). |
| `configuredBudgetAxisCols(config)` | Les colonnes d'axe budget effectives. |
| `groupExtras(extraData, groupCols)` | Reconstruit les dimensions d'identité à partir du JSON `extraData` enregistré. |
| `parseExtraData / writeJson` | Lecture / écriture JSON des champs en plus avec l'`ObjectMapper` partagé. |

`isOrderRecord(config)` dit si les enregistrements d'un pipeline sont des commandes (`COMMANDE`), qui portent plus de champs.

Pas d'endpoint : c'est un `@Component` utilisé par la normalisation et l'identité du moteur.
