# 14 — Lancer la démo des widgets (`widget-demo/`)

## En bref

Le dossier `widget-demo/` contient une fausse page ERP pour tester les widgets en local :
- `sign-and-serve.mjs` : un petit serveur Node qui **joue le rôle du backend de l'ERP** (il signe les jetons) et sert de relais vers AnomalyIQ ;
- `demo.html` : la page qui affiche les trois widgets.

## Schéma

```mermaid
sequenceDiagram
  autonumber
  participant CMD as Terminal
  participant H as sign-and-serve.mjs (:5500)
  participant B as demo.html (navigateur)
  participant AQ as Backend AnomalyIQ (:8080)

  CMD->>H: démarre avec WIDGET_ISSUER et WIDGET_EXTERNAL_ID
  B->>H: GET http://localhost:5500/
  H-->>B: demo.html
  B->>H: GET /api/widgets/embed/widgets.esm.js
  H->>AQ: relais vers :8080
  AQ-->>B: le bundle des widgets
  B->>H: GET /token
  H->>H: signe un JWT RS256 avec keys/private.pem
  H-->>B: le jeton
  B->>H: GET /api/widgets/alerts (Bearer JWT)
  H->>AQ: relais vers :8080
  AQ->>AQ: vérifie avec la clé publique du connecteur
  AQ-->>B: les données du tenant
```

## Lancer la démo

1. Démarrer le backend Java (`AnomalyDetectionApplication`, port `8080`).
2. À la racine du projet, lancer le serveur de démo. La syntaxe dépend du terminal.

**Windows — PowerShell**

```powershell
# Avec le connecteur GroundTruth
$env:WIDGET_ISSUER="groundtruth"; $env:WIDGET_EXTERNAL_ID="groundtruth"; node widget-demo/sign-and-serve.mjs

# Avec le connecteur AskGo (tenant inami)
$env:WIDGET_ISSUER="askgo"; $env:WIDGET_EXTERNAL_ID="inami"; node widget-demo/sign-and-serve.mjs
```

**Git Bash, Linux, macOS**

```bash
# Avec le connecteur GroundTruth
WIDGET_ISSUER=groundtruth WIDGET_EXTERNAL_ID=groundtruth node widget-demo/sign-and-serve.mjs

# Avec le connecteur AskGo (tenant inami)
WIDGET_ISSUER=askgo WIDGET_EXTERNAL_ID=inami node widget-demo/sign-and-serve.mjs
```

À noter : la forme `NOM=valeur commande` ne marche pas dans PowerShell (erreur « Le terme «WIDGET_ISSUER=askgo» n'est pas reconnu »). Sans Node installé, utiliser la commande Docker de [DOCKER.md](../../DOCKER.md).

3. Ouvrir **http://localhost:5500**.
4. Un bandeau vert s'affiche : `Widgets chargés — JWT ERP signé et vérifié par le connecteur.`

## Les deux variables

| Variable | Va dans le jeton | Doit correspondre à |
|---|---|---|
| `WIDGET_ISSUER` | `iss` | l'émetteur configuré sur le connecteur (ex. `askgo`, `groundtruth`). Sinon : « Unknown or unconfigured ERP issuer » |
| `WIDGET_EXTERNAL_ID` | `externalId` | l'external id du tenant sur ce connecteur (ex. `inami`) |

Valeurs par défaut : `inamigt` pour les deux.

## Ce que fait `sign-and-serve.mjs`

| Rôle | Détail |
|---|---|
| Clé privée | lit `widget-demo/keys/private.pem` (dans la vraie vie, c'est l'ERP qui la garde) |
| `GET /token` | signe un JWT : `iss`, `externalId`, `aud = anomalyiq-widgets`, `scope = alerts:read alerts:feedback anomalies:read score:read`, expiration **9 minutes** (sous la limite de 10) |
| Relais `/api/*` | renvoie les appels du port 5500 vers le port 8080, pour éviter le blocage CORS du navigateur |

## Le script de `demo.html`

```javascript
const WIDGETS_BASE = "/api/widgets";
try {
  // 1. Charger le bundle : enregistre les balises <anomaly-*>
  const { configureAnomalyWidgets } = await import(`${WIDGETS_BASE}/embed/widgets.esm.js`);
  // 2. Demander un jeton tout neuf au serveur Node
  const token = (await fetch("/token").then((r) => r.text())).trim();
  // 3. Donner le jeton aux widgets : chaque appel part avec "Authorization: Bearer <token>"
  configureAnomalyWidgets({ endpoint: WIDGETS_BASE, token });
  // 4. Afficher les widgets
  document.getElementById("widgets").hidden = false;
  setStatus("Widgets chargés — JWT ERP signé et vérifié par le connecteur.", "ok");
} catch (error) {
  setStatus(`Échec du chargement des widgets : ${error?.message || error}.`, "err");
}
```

## Essayer les widgets (GroundTruth)

- **Score Checker** : Montant `7000`, Date `01/09/2026`, centre `C10`, article `A100`, fournisseur `Foncia SA` → **Run score** → score 100, **CRITIQUE** 🔴.
- **Alerts** : les alertes en attente du tenant.
- **Anomalies** : toutes les anomalies détectées (ex. série `C10 · A100`, montant 500 €, médiane de référence 4 985 €, score 100 %).

D'autres valeurs à tester sont dans [17-tests](../17-tests/).
