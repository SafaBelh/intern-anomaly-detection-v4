# common — outils partagés et gestion globale des erreurs

## Ce que fait ce module

`common` regroupe des outils utilisés par tous les modules, sans logique métier : le gestionnaire global des erreurs (qui transforme une exception en réponse HTTP), les outils de sécurité SQL utilisés par l'adaptateur SQL, et de petits outils JSON / nombres / textes. Pas d'entité, pas d'endpoint.

```txt
common/
  exception/   14 exceptions typées + GlobalExceptionHandler
  util/        SqlDialect, SqlSelectGuard, SqlIdentifierValidator, JoinConditionValidator,
               JsonUtil, NumberUtil, StringUtil
```

## Classes importantes

| Classe | Rôle |
|---|---|
| `exception/GlobalExceptionHandler` | `@RestControllerAdvice` qui associe chaque exception (introuvable, conflit, document invalide, moteur Python, exécution de pipeline…) au bon statut HTTP et au bon corps de réponse. Un seul endroit décide de la forme des erreurs. |
| `util/SqlSelectGuard` | N'autorise que des **SELECT en lecture seule** avant d'exécuter un SQL d'utilisateur ou d'adaptateur (espace de travail H2 + découverte du schéma). |
| `util/SqlIdentifierValidator` | N'accepte que des noms SQL valides (tables / colonnes), pour qu'un nom inséré dans une requête ne puisse pas injecter du SQL. |
| `util/JoinConditionValidator` | Vérifie qu'une condition de jointure `ON` est une égalité simple et sûre. |
| `util/SqlDialect` | Les détails SQL propres à chaque base (guillemets, motifs de schéma), pour que JDBC fonctionne sur Postgres / Oracle / H2. |
| `util/NumberUtil.parseFlexibleAmount` | Lecture souple des montants, utilisée par le normaliseur. |
| `util/JsonUtil / StringUtil` | Outils de lecture / écriture JSON et outils de texte qui gèrent les valeurs nulles ou vides. |

Les outils `Sql*` sont la base de la sécurité de l'adaptateur SQL (voir [engine/adapter](../engine/adapter/ADAPTER_README.md)). Les exceptions sont levées par les services des modules et affichées de la même façon par `GlobalExceptionHandler`.

Documentation complète : [DOCUMENTATION/16-common](../../../../../../../../../DOCUMENTATION/16-common/).
