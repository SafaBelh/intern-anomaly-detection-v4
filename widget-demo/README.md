# Widgets AnomalyIQ — démo d'un ERP externe

Une démo **autonome** qui joue le rôle de l'ERP d'une organisation qui intègre les widgets AnomalyIQ. Elle est à part du produit (`client/` et `server/` ne la connaissent pas).

```mermaid
flowchart LR
  B["Navigateur<br/>demo.html"] -->|"GET /token"| H["sign-and-serve.mjs<br/>:5500 — joue l'ERP"]
  H -->|"JWT signé<br/>clé privée"| B
  B -->|"/api/widgets/... + Bearer JWT"| H
  H -->|"relais"| AQ["Backend AnomalyIQ<br/>:8080 — vérifie avec la clé publique"]
```

Ce que fait la démo :
1. elle possède une **paire de clés RSA de démo** (`keys/private.pem`, `keys/public.pem`) ;
2. elle signe un **JWT widget** court : `iss`, `aud: anomalyiq-widgets`, `externalId`, `scope`, `exp` (9 minutes) ;
3. elle sert une page (`demo.html`) qui affiche `<anomaly-score-checker>`, `<anomaly-alerts-workspace>` et `<anomaly-anomalies-workspace>` ;
4. elle relaie `/api/*` vers le backend, pour que le navigateur reste sur une seule origine (pas de réglage CORS pour la démo).

Le produit ne stocke que la **clé publique et l'émetteur** sur le connecteur, et vérifie la signature.

## Les clés

Le dossier `keys/` est **volontairement enregistré dans le dépôt** : c'est une paire de clés de démo fixe, dont la clé publique est déjà dans les connecteurs `askgo` et GroundTruth-INAMI. La démo marche donc sur n'importe quel poste, sans recoller de clé. Si `keys/` est absent, le script crée une nouvelle paire au premier lancement et affiche la clé publique, à coller dans `authentication.publicKey` du connecteur. Un vrai ERP génère et garde sa propre clé privée.

## Lancer

Le backend AnomalyIQ doit tourner sur le port 8080, et le tenant à afficher doit être déployé avec un pipeline de factures. Node doit être installé (vérifier avec `node -v`).

Les commandes se lancent **depuis le dossier `widget-demo/`** :

```powershell
cd widget-demo
```

À noter : la syntaxe change selon le terminal. `NOM=valeur commande` marche seulement dans un terminal bash (Git Bash, Linux, macOS). Dans PowerShell, elle donne l'erreur « Le terme «WIDGET_ISSUER=askgo» n'est pas reconnu ».

### Windows — PowerShell

```powershell
# AskGo, tenant inami
$env:WIDGET_ISSUER="askgo"; $env:WIDGET_EXTERNAL_ID="inami"; node sign-and-serve.mjs

# GroundTruth
$env:WIDGET_ISSUER="groundtruth"; $env:WIDGET_EXTERNAL_ID="groundtruth"; node sign-and-serve.mjs

# GroundTruth-INAMI (valeurs par défaut) : vider d'abord les variables
Remove-Item Env:WIDGET_ISSUER, Env:WIDGET_EXTERNAL_ID -ErrorAction SilentlyContinue; node sign-and-serve.mjs
```

Les variables `$env:` restent actives dans toute la fenêtre PowerShell. Pour changer de tenant, relancer la ligne voulue.

### Git Bash, Linux, macOS

```bash
# AskGo, tenant inami
WIDGET_ISSUER=askgo WIDGET_EXTERNAL_ID=inami node sign-and-serve.mjs

# GroundTruth
WIDGET_ISSUER=groundtruth WIDGET_EXTERNAL_ID=groundtruth node sign-and-serve.mjs

# GroundTruth-INAMI (valeurs par défaut)
node sign-and-serve.mjs
```

Ouvrir http://localhost:5500 : les widgets se chargent avec un jeton tout neuf.

Sans Node installé, voir la commande Docker dans [DOCKER.md](../DOCKER.md). Si le port 5500 est déjà pris (« port is already allocated »), arrêter l'autre démo d'abord (`Ctrl+C` dans sa fenêtre, ou `docker ps` puis `docker rm -f <nom>`).

## Configuration (variables d'environnement)

| Variable | Défaut | Sens |
|---|---|---|
| `ANOMALY_API_BASE` | `http://localhost:8080` | Adresse du backend AnomalyIQ (cible du relais) |
| `WIDGET_ISSUER` | `inamigt` | `iss` du JWT : doit être égal à `authentication.issuer` du connecteur |
| `WIDGET_EXTERNAL_ID` | `inamigt` | external id du tenant relié au connecteur |
| `PORT` | `5500` | Port de la page de démo |

Pour une vraie page ERP sur un vrai serveur : mettre l'URL `/api/widgets` du backend dans `endpoint` de `configureAnomalyWidgets(...)`, et autoriser l'origine de l'ERP dans la configuration CORS du backend.

Explications détaillées : [DOCUMENTATION/14-widget/demo.md](../DOCUMENTATION/14-widget/demo.md).
