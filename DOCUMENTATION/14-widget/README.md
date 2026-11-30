# 14 — Widgets intégrés dans un ERP (`widget/`)

## En bref

Les utilisateurs travaillent toute la journée dans leur ERP (AskGo, Ordiges…). Les widgets permettent d'**afficher des petits écrans AnomalyIQ directement dans l'ERP** : alertes, anomalies, score d'une facture. La sécurité repose sur une paire de clés : l'ERP signe un jeton avec sa **clé privée**, AnomalyIQ le vérifie avec la **clé publique** enregistrée sur le connecteur. Aucun secret n'est partagé. Pour lancer la démo : [`demo.md`](demo.md).

## Schéma

```mermaid
sequenceDiagram
  participant EB as Backend ERP (clé privée)
  participant EF as Page ERP
  participant W as Widget (widgets.esm.js)
  participant AQ as Backend AnomalyIQ (clé publique)

  Note over EB,AQ: 0. L'admin colle la clé publique + l'émetteur sur le connecteur
  EF->>W: charge /api/widgets/embed/widgets.esm.js
  EF->>EB: demande un jeton pour la session
  EB->>EB: signe un JWT RS256 (iss, aud, externalId, scope, exp ≈ 9 min)
  EB-->>EF: JWT (la clé privée reste sur le serveur)
  EF->>W: configure le widget avec le jeton
  W->>AQ: GET /api/widgets/alerts · Authorization: Bearer JWT
  AQ->>AQ: vérifie la signature, trouve le tenant par externalId
  AQ-->>W: données de ce tenant seulement
```

![Flux d'une requête widget](../diagrams/widgetsFlow.png)

## Fichiers clés

| Fichier | Rôle |
|---|---|
| [`widget/web/WidgetApiController.java`](../../server/java-backend/src/main/java/com/anomaly/detection/widget/web/WidgetApiController.java) | Toutes les routes `/api/widgets/...` |
| [`security/WidgetTokenService.java`](../../server/java-backend/src/main/java/com/anomaly/detection/security/WidgetTokenService.java) | Vérification du jeton |
| `connector/service/WidgetConfigService.java` | Thème et réglages des widgets (Widget Studio) |
| `client/src/features/widgets/embed/` | Code des widgets (web components Lit) |
| `server/java-backend/src/main/resources/static/widgets/embed/widgets.esm.js` | Le bundle compilé, servi par le backend |

## Comment ça marche

**Les balises**

| Balise | Rôle |
|---|---|
| `<anomaly-alerts-workspace>` | Liste des alertes à traiter |
| `<anomaly-anomalies-workspace>` | Liste des anomalies, détail, décision |
| `<anomaly-score-checker>` | Score d'une facture en direct |

Sans `widgets.esm.js`, le navigateur ne connaît pas ces balises. Une fois le script importé, il les enregistre (`customElements.define`) et les affiche.

**Intégrer dans une page ERP**

```html
<anomaly-alerts-workspace company-name="Mon ERP" status-filter="PENDING"></anomaly-alerts-workspace>

<script type="module">
  import { configureAnomalyWidgets } from "https://<backend>/api/widgets/embed/widgets.esm.js";
  const { token } = await fetch("/api/mon-erp/get-anomaly-token").then(r => r.json());
  configureAnomalyWidgets({ endpoint: "https://<backend>/api/widgets", token });
</script>
```

On peut aussi passer un `tokenProvider` (avec `setupAnomalyWidgets`) : le widget redemande alors un jeton quand il en a besoin.

**Le contenu du jeton**

```json
{ "iss": "askgo", "aud": "anomalyiq-widgets", "externalId": "inami",
  "scope": "alerts:read alerts:feedback anomalies:read score:read",
  "iat": 1725540000, "exp": 1725540540 }
```

| Champ | Rôle |
|---|---|
| `iss` | l'émetteur, doit correspondre à celui du connecteur |
| `aud` | toujours `anomalyiq-widgets` |
| `externalId` | le tenant dans l'ERP, relié à notre tenant par le lien de la partie [04](../04-tenant/) |
| `scope` | ce que le widget a le droit de faire |
| `exp` | expiration, **10 minutes maximum** |

**La vérification** (`WidgetTokenService`)
1. Lire `iss` pour savoir quelle clé publique utiliser.
2. Trouver le connecteur (par émetteur configuré, ou par nom).
3. Vérifier la signature RS256 et l'audience.
4. Vérifier que l'expiration existe et ne dépasse pas 10 minutes.
5. Lire `externalId`, puis vérifier le scope de la route.

Réponses : **401** jeton refusé, **400** jeton valide mais sans `externalId`, **403** scope manquant.

**Pourquoi c'est sûr**
- La clé privée ne quitte jamais l'ERP ; AnomalyIQ ne garde que la clé publique.
- Le navigateur ne reçoit qu'un jeton de courte durée, rien de réutilisable.
- `externalId` est dans le jeton signé : le modifier casse la signature (401).

**Les routes** (préfixe `/api/widgets`)

| Route | Scope | Widget |
|---|---|---|
| `GET /embed/widgets.esm.js` | aucun (public) | tous |
| `GET /theme` | jeton valide | tous |
| `GET /alerts` · `/alerts/{id}` | `alerts:read` | alertes |
| `POST /feedback/{alertId}` · `/anomalies/{id}/feedback` | `alerts:feedback` | alertes, anomalies |
| `GET /anomalies` · `/{id}` · `/{id}/distribution` · `/aggregate` | `anomalies:read` | anomalies |
| `GET /score-check/schema` · `POST /score-check` | `score:read` | score |
| `GET /budget/analysis` · `/budget/series-analysis` | `budget:read` | budget |
| `GET /stats` | `stats:read` | stats |

Admin (Widget Studio) : `GET /api/admin/connectors`, `GET` / `PUT /api/admin/connectors/{id}/widget-config`.

**Le widget de score** — il demande d'abord `/score-check/schema`, qui renvoie les champs à remplir pour ce tenant (montant, date, puis les dimensions de regroupement). Le formulaire est construit à partir de cette liste, et tous les champs sont obligatoires, car la série est retrouvée à partir des dimensions (voir [06](../06-pipeline/)).

```json
[ { "name": "amount", "label": "Montant", "type": "number", "required": true, "dimension": false },
  { "name": "date", "label": "Date", "type": "date", "required": true, "dimension": false },
  { "name": "cost_center", "label": "Centre de coût", "type": "text", "required": true, "dimension": true } ]
```

**Pourquoi `widgets.esm.js` est dans le backend Java** — le backend sert à la fois l'API et le fichier. Le bundle et l'API sont donc toujours de la même version. Après une modification du code des widgets, il faut relancer `npm run build:widgets` pour régénérer le fichier.

**Aperçu dans l'admin** — dans le Widget Studio, les widgets s'affichent avec `preview=true` et des données d'exemple, sans appel réseau.
