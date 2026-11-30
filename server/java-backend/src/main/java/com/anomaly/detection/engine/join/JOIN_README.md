# engine/join — jointure en mémoire (sources CSV / API)

## Ce que fait ce sous-dossier

Une source JDBC fait ses jointures en SQL. Les sources CSV et API n'ont pas de moteur SQL au moment de la lecture : quand un pipeline utilise **deux tables ou plus** et déclare des jointures, ce dossier les joint **en mémoire** avant que les lignes arrivent au SQL d'adaptateur ou au normaliseur. Il est utilisé par `CsvAdapter.fetchJoinedCsv` (voir [engine/adapter](../adapter/ADAPTER_README.md)).

| Fichier | Rôle |
|---|---|
| `JoinEdgeParser.java` | Transforme les `JoinConfigDTO` (table cible + condition `ON`) en `JoinEdge`. |
| `InMemoryJoiner.java` | Exécute les jointures : une jointure par hachage qui produit des lignes avec colonnes préfixées. |

## `JoinEdgeParser.parse(joins)`

Transforme chaque `JoinConfigDTO` en `InMemoryJoiner.JoinEdge` :
- lit l'alias cible (`resolveToRef`) et la condition `ON` (`resolveCondition`) ;
- vérifie que la condition est une **égalité simple** via `JoinConditionValidator.validateEquiJoin` (une jointure sur plusieurs clés avec `AND` n'est pas acceptée en mode CSV, avec un message clair) ;
- découpe `a.col = b.col` en deux `ColumnRef` et oriente la jointure pour que la cible soit à droite ;
- gère `type = "LEFT"` pour les jointures externes gauches.

## `InMemoryJoiner.join(baseAlias, sourcesByAlias, edges)`

```mermaid
flowchart TD
  base["lignes de la table de base (alias.col)"] --> loop["pour chaque JoinEdge"]
  loop --> idx["index de hachage de la table de droite sur sa colonne de jointure"]
  idx --> match{"la valeur de gauche correspond ?"}
  match -->|oui| merge["fusionne la ligne de droite (alias.col) dans chaque ligne de gauche"]
  match -->|"non, LEFT"| keep["garde la ligne de gauche"]
  match -->|"non, jointure interne"| drop["retire la ligne de gauche"]
  merge --> acc["cumule → jointure suivante"]
  keep --> acc
```

- Chaque colonne est disponible **préfixée** (`alias.colonne`) et aussi sans préfixe quand son nom est **unique** parmi toutes les sources (`uniqueColumnNames`) : le SQL d'adaptateur et le mapping peuvent utiliser les deux formes.
- Les jointures s'appliquent de gauche à droite, chacune avec un index de hachage sur la table de droite (`rightByKey`), ce qui reste rapide sur de gros fichiers.

## Fonctions importantes

| Fonction | Rôle |
|---|---|
| `JoinEdgeParser.parse(joins)` | Config → jointures par égalité validées. |
| `InMemoryJoiner.join(base, sources, edges)` | La jointure par hachage qui produit les lignes fusionnées. |
| `InMemoryJoiner.qualify(...)` | Produit `alias.col` et, si unique, `col`. |

Ce sont des classes utilitaires pures (pas de bean Spring, pas d'endpoint), appelées par `CsvAdapter`.
