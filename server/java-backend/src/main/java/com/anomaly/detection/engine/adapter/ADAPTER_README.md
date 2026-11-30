# engine/adapter — le contrat de source (JDBC · CSV · API → une seule forme)

## L'idée

Chaque ERP est différent : certains exposent une base SQL, d'autres une API REST, d'autres envoient des exports CSV. AnomalyIQ n'écrit pas de Java propre à chaque ERP. **Les trois types de source arrivent à la même forme** : `List<Map<String,String>>`, une liste de lignes `colonne → valeur`. À partir de là, le reste du moteur (normaliseur, séries, détection) ne sait pas d'où viennent les données.

Le **contrat** est une interface Java (`DataSourceAdapter`) ; les **adaptateurs** en sont trois implémentations ; et le **SQL d'adaptateur** est la requête écrite par l'admin qui transforme n'importe quel schéma en document générique (montant / date / statut / axes de groupe / axes budget).

```mermaid
flowchart TD
  subgraph Sources
    J[("Base JDBC")]
    C["Fichiers CSV"]
    A["API REST"]
  end
  J --> JA["JdbcAdapter"]
  C --> CA["CsvAdapter"]
  A --> AA["ApiAdapter"]
  JA --> U["List&lt;Map&lt;String,String&gt;&gt;<br/>lignes uniformes"]
  CA --> U
  AA --> U
  U --> NM["DocumentNormalizer"]
```

## Les fichiers

| Fichier | Rôle |
|---|---|
| `DataSourceAdapter.java` | Le contrat : `fetch`, `fetchByKeys`, `preview`. |
| `AdapterContext.java` | Choisit l'adaptateur selon le `SourceType` (CSV / JDBC / API). |
| `JdbcAdapter.java` | Lit une source SQL via un pool de connexions. |
| `CsvAdapter.java` | Lit un ou plusieurs CSV : simple, joints, ou via le SQL d'adaptateur dans H2. |
| `ApiAdapter.java` | Lit une API REST paginée : par chemins de champs, ou via le SQL d'adaptateur dans H2. |
| `JdbcQueryBuilder.java` | Construit le `SELECT` / `WHERE` JDBC (statuts + fenêtre de dates + curseur + filtre tenant). |
| `H2SqlWorkspace.java` | Charge les lignes CSV / API dans des tables H2 en mémoire pour exécuter *le même* SQL d'adaptateur. |

## Le contrat — `DataSourceAdapter`

```java
List<Map<String,String>> fetch(Pipeline, PipelineConfigDTO, LocalDate since);   // import principal
List<Map<String,String>> fetchByKeys(Pipeline, PipelineConfigDTO, List<String>); // réconciliation (JDBC)
PreviewResult preview(PipelineConfigDTO);                                        // colonnes + lignes d'exemple
```

- **`fetch`** : l'import. `since` est la borne basse incrémentale (le curseur) ; `null` veut dire « tout, dans la fenêtre configurée ».
- **`fetchByKeys`** : relit des lignes précises par leur clé source pour mettre à jour leur statut. Implémenté par `JdbcAdapter`.
- **`preview`** : la liste des colonnes + quelques lignes d'exemple pour l'écran de mapping.

`AdapterContext.getAdapter(SourceType)` est un simple `switch` : c'est le seul endroit qui dépend du type de source.

## SQL d'adaptateur + espace H2

Le SQL d'adaptateur est un `SELECT` écrit par l'admin qui projette les colonnes de la source sur le document générique, par exemple :

```sql
SELECT f.invoice_id, s.supplier_name, f.cost_center,
       f.invoice_date, f.amount, f.status
FROM factures f JOIN suppliers s ON f.supplier_code = s.supplier_code
```

- Pour une source **JDBC**, ce SQL (construit par `JdbcQueryBuilder`) tourne directement sur la base de l'organisation.
- Pour les sources **CSV** et **API**, `H2SqlWorkspace` **charge les lignes dans des tables H2 en mémoire** et exécute *le même* SQL dessus. Jointures, sommes et `GROUP BY` marchent donc pareil quelle que soit la source.

```mermaid
flowchart LR
  raw["lignes CSV / API"] --> stage["H2SqlWorkspace.run<br/>tables H2 en mémoire"]
  stage --> guard["SqlSelectGuard : SELECT en lecture seule"]
  guard --> exec["exécute le SQL d'adaptateur"]
  exec --> rows["lignes uniformes → normaliseur"]
```

`H2SqlWorkspace` impose un **SELECT en lecture seule** via `SqlSelectGuard` et utilise une base jetable différente à chaque appel (nom et mot de passe aléatoires).

## JdbcAdapter — lecture directe de la base

```mermaid
flowchart TD
  f["fetch(pipeline, config, since)"] --> qb["JdbcQueryBuilder.buildQuery(config, since)"]
  qb --> parts["QueryParts : sql + paramètres"]
  parts --> pool["getDataSource() — pool HikariCP par url|user"]
  pool --> ex["executeQuery : PreparedStatement + paramètres liés"]
  ex --> map["ResultSet → List&lt;Map&lt;String,String&gt;&gt; par nom de colonne"]
```

- **Pool de connexions** : un pool HikariCP par `jdbcUrl|username` (5 connexions max), gardé en cache. Un thread `jdbc-pool-evictor` ferme les pools inutilisés depuis plus de 60 min ; `closeDataSource` ferme le pool quand un pipeline est supprimé.
- **Toujours paramétré** : les valeurs passent par `PreparedStatement.setObject`, jamais concaténées.
- **`fetchByKeys`** relit les clés par paquets de 500.
- **`validate`** exécute la requête avec `setMaxRows(1)` pour vérifier la config d'un connecteur avant de l'enregistrer.

### Lecture seule à trois niveaux

1. **Front** : l'atelier SQL (`model/sqlSelectGuard.js`) bloque le SQL qui n'est pas en lecture seule avant l'envoi.
2. **Application** : `SqlSelectGuard.assertReadOnlySelect` s'applique partout où le SQL d'adaptateur est exécuté (`JdbcQueryBuilder`, `H2SqlWorkspace`, `SchemaDiscoveryService`, `SeriesProfileDataFetcher`) : SELECT / WITH seulement, une seule instruction, commentaires retirés, mots interdits refusés.
3. **Base** : `JdbcAdapter` ouvre la connexion avec `setReadOnly(true)`. Le plus solide côté exploitation : se connecter à chaque source avec un utilisateur qui n'a que les droits `SELECT`.

### Le `WHERE` construit par `JdbcQueryBuilder`

Des conditions indépendantes, reliées par `AND`, ajoutées seulement si elles sont configurées :

| Condition | Source |
|---|---|
| `statusCol IN (?, …)` | `effectiveImportStatuses()` |
| `date >= ?` | `importStartDate` (début de la fenêtre) |
| `date <= ?` | `importEndDate` (fin de la fenêtre) |
| `(date > ? OR (date = ? AND key > ?))` ou `date >= ?` | curseur incrémental (`since` + `cursorKey`) |
| `tenantIdColumn = ?` | filtre tenant d'une source partagée (`TenantContext.externalId`) |

## CsvAdapter — trois modes

```mermaid
flowchart TD
  f["fetch(pipeline, config, since)"] --> mode{"mode ?"}
  mode -->|"SQL d'adaptateur"| h2["H2SqlWorkspace.run(loadCsvTables, adapterSql)"]
  mode -->|"≥ 2 tables CSV + jointures"| jn["fetchJoinedCsv → InMemoryJoiner"]
  mode -->|sinon| one["readSingleCsv"]
  h2 --> flt["filtre en mémoire : date ≥ since"]
  jn --> flt
  one --> flt
  flt --> out["lignes uniformes"]
```

- **Lecture** (`parseReader`) avec Apache Commons CSV : la première ligne est l'en-tête, espaces retirés, chaîne vide = null.
- **Chemins** (`extractCsvPath`) relatifs à `app.uploads.dir`.
- **Uploads** : `previewFromUpload` et `fetchFromUpload` lisent directement un `MultipartFile` pour l'assistant.
- `since` est appliqué ligne par ligne sur la date mappée ; la fenêtre d'import complète est ensuite vérifiée par `DocumentNormalizer`.

## ApiAdapter — API REST paginée

```mermaid
flowchart TD
  f["fetch(pipeline, config, since)"] --> loop["callEndpoint : page=1..N"]
  loop --> req["GET apiEndpoint?page=&since= (+ en-tête d'auth)"]
  req --> arr["resolveArray : racine ou data/items/results/documents/records"]
  arr --> m{"SQL d'adaptateur ?"}
  m -->|oui| rawflat["rawRows (JSON aplati) → H2SqlWorkspace.run(adapterSql)"]
  m -->|non| mapped["mapRows : extractPath(field.path) → alias canoniques"]
  rawflat --> out["lignes uniformes"]
  mapped --> out
```

- **Pagination** : ajoute `page=` (et `since=` en incrémental) jusqu'à une page vide ou la limite de lignes.
- **Authentification** : envoie `authHeader: authToken` si configuré.
- **Tableau des données** (`resolveArray`) : à la racine, ou sous `data` / `items` / `results` / `documents` / `records`.
- **Champs** (`extractPath`) : chemins JSON à points et index de tableau (ex. `order.lines.0.total`).

## Ce qui sort

Quel que soit l'adaptateur, `fetch` renvoie `List<Map<String,String>>`. Les clés sont soit les noms de colonnes de la source (JDBC / CSV / joints), soit des alias canoniques (API `mapRows`) ; `DocumentNormalizer` et `TypedRecordSupport` gèrent les deux. Les adaptateurs n'ont pas d'endpoint : ils sont appelés par les étapes d'exécution, et les aperçus passent par les contrôleurs pipeline / connecteur.
