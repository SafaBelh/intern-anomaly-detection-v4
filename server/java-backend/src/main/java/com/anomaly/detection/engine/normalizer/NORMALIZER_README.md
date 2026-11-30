# engine/normalizer — des lignes brutes de l'ERP aux documents typés

## Ce que fait ce sous-dossier

La normalisation prend les **lignes brutes** lues par un adaptateur (toutes les sources deviennent une `List<Map<String,String>>` de `colonne → texte`) et transforme chacune en **`DocumentDTO`** propre et typé. C'est ici que « ce que l'ERP a donné » devient « un document générique avec un montant, une date, un statut, une identité de groupe et un axe budget ».

| Fichier | Rôle |
|---|---|
| `DocumentNormalizer.java` | Valide et transforme une ligne (ou un lot) en `DocumentDTO`, ou l'écarte avec une raison. |
| `NormalizationResult.java` | Le résultat : les `DocumentDTO` valides et les `SkippedRow` (ligne brute + raison + numéro de ligne). |

La partie difficile (construire l'identité de groupe et la clé budget à partir de la config) est faite par **`engine/record/TypedRecordSupport`**.

## Place dans une exécution

```mermaid
flowchart LR
  A["Lecture par l'adaptateur<br/>lignes brutes"] --> N["DocumentNormalizer.normalizeAll"]
  N --> V["DocumentDTO valides"]
  N --> S["lignes écartées + raisons"]
  V --> R["RunDocumentProcessor<br/>statut · doublons · SeriesResolver"]
```

Le normaliseur ne touche pas la base et n'a **pas d'endpoint** : c'est un `@Component` appelé par les étapes d'exécution, avec comme seules entrées les lignes brutes et le `PipelineConfigDTO`.

## Le traitement d'une ligne (`normalize`)

```mermaid
flowchart TD
  start["ligne brute + config"] --> ci["vue insensible à la casse"]
  ci --> gk["buildConfiguredGroupKey()"]
  gk -->|"vide"| skip1["ÉCARTÉE : clé de groupe vide"]
  gk --> amt["montant + parseFlexibleAmount"]
  amt -->|"vide / illisible / ≤ 0"| skip2["ÉCARTÉE : montant"]
  amt --> dt["date + parseDate (7 formats)"]
  dt -->|"vide / illisible"| skip3["ÉCARTÉE : date"]
  dt --> win{"fenêtre d'import ?"}
  win -->|"avant importStartDate"| skip4["ÉCARTÉE : avant le début"]
  win -->|"après importEndDate"| skip5["ÉCARTÉE : après la fin"]
  win --> build["construit le DocumentDTO"]
  build --> label["groupLabel · extraFields · sourceStatus · sourceKey · budgetAxisKey"]
  label --> out["DocumentDTO"]
```

Dans l'ordre :

1. **Ligne insensible à la casse** : `Amount` ou `amount`, c'est pareil.
2. **Commande ou facture** : `isOrderRecord(config)` est vrai pour un pipeline `COMMANDE` ; les commandes portent plus de champs en plus.
3. **Clé de groupe** (l'identité de la série) : `buildConfiguredGroupKey`. Écartée si vide.
4. **Montant** : lu puis converti par `NumberUtil.parseFlexibleAmount`. Écarté si vide, illisible ou `≤ 0`.
5. **Date** : lue (avec repli sur une colonne `date`), puis `parseDate`. Écartée si vide ou illisible.
6. **Fenêtre d'import** : écartée si la date est avant `importStartDate` ou après `importEndDate`.
7. **Libellé du groupe** : `buildConfiguredGroupLabel`, par exemple « `SUP001 · CC-NORTH` ».
8. **Champs en plus** : pour les commandes `orderExtraFields`, plus la colonne de statut et les `extraFields` configurés.
9. **Clé source** : la colonne `sourceKeyColumn` ; sans clé naturelle, `Document.fingerprint(groupKey, amount, date)`.
10. **Clé budget** : `buildBudgetAxisKey` (voir plus bas).
11. **Assemblage** du `DocumentDTO`.

| Fonction | Rôle |
|---|---|
| `normalizeAll(rawRows, config)` | Traitement d'un lot ; renvoie `NormalizationResult` (valides + écartées). |
| `normalize(raw, config)` | Le traitement d'une ligne ci-dessus. |
| `parseDate(raw)` | Essaie 7 formats (`yyyy-MM-dd`, `dd/MM/yyyy`, `MM/dd/yyyy`, `dd-MM-yyyy`, `yyyy/MM/dd`, `d MMM yyyy`, `MMM d, yyyy`). |
| `resolveSourceStatus(...)` | Ordre du statut : `importStatusColumn` → `mapping.status` → colonne `status`. |

## L'identité du groupe (`TypedRecordSupport`)

La **clé de groupe** est la valeur la plus importante produite ici : c'est l'identité de la série du document. Tout ce qui suit (série, profil, doublons) s'appuie dessus, donc elle est toujours construite de la même façon.

`buildConfiguredGroupKey(row, config)` :
- lit les colonnes de regroupement (`groupByCols`, sinon `groupCols`) ;
- trouve chaque valeur avec `resolveGroupValue` (la colonne exacte, puis la partie après le dernier `.`) ;
- produit des paires `libellé=valeur` séparées par `|` (le libellé est l'alias ERP s'il existe, sinon le nom de colonne) ;
- renvoie `null` si toutes les valeurs sont vides.

```
groupByCols = [supplier_code, cost_center]
ligne       = { supplier_code: "SUP001", cost_center: "CC-NORTH" }
groupKey    = "supplier_code=SUP001|cost_center=CC-NORTH"
groupLabel  = "SUP001 · CC-NORTH"
```

`buildBudgetAxisKey(row, config)` construit le **pointeur budget** de la même façon, à partir d'une *autre* liste (`budgetAxisCols`). Pour chaque axe, il retrouve la colonne physique (`budgetAxisColumns`, puis un alias de `extraFields`, puis le nom de l'axe) : le même axe logique (`centre`) se retrouve que la table s'appelle `sercbu` ou `ptrcle1`. Les morceaux sont assemblés par `BudgetKeys.join`.

## Le résultat (`NormalizationResult`)

```
NormalizationResult
  ├─ validDocuments : List<DocumentDTO>     → vers RunDocumentProcessor
  └─ skippedRows    : List<SkippedRow>      → affichées dans le rapport d'exécution
         SkippedRow { rawRow, reason, rowNumber (à partir de 1) }
```

Une ligne écartée n'est pas une erreur : une exécution peut importer certaines lignes et en écarter d'autres. Le rapport d'exécution montre la raison de chaque ligne écartée.
