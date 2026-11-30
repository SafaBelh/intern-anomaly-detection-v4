# AnomalyIQ — Documentation

## En bref

AnomalyIQ lit les factures et les commandes d'un ERP, apprend ce qui est « normal » pour chaque groupe de documents (par exemple les factures télécom d'un centre), et lève une alerte quand un document sort de la normale. Une personne confirme ou rejette l'alerte, et le système en tient compte. Un module budget compare aussi les dépenses aux enveloppes votées.

## Les 5 étapes du produit

```mermaid
flowchart LR
  ING["<b>IMPORTER</b><br/>lire l'ERP"] --> LEARN["<b>APPRENDRE</b><br/>profil par série"]
  LEARN --> DETECT["<b>DÉTECTER</b><br/>noter chaque document"]
  DETECT --> ALERT["<b>ALERTER</b><br/>une personne décide"]
  ALERT --> ADAPT["<b>S'ADAPTER</b><br/>un rejet élargit la tolérance"]
  ADAPT -.-> DETECT

  classDef v fill:#dbeafe,stroke:#2563eb,color:#0c2340
  class ING,LEARN,DETECT,ALERT,ADAPT v
```

## Le chemin d'un document

```mermaid
flowchart TB
  A["Base de l'ERP<br/>une nouvelle facture"] -->|"pipeline (06) + connecteur (05)"| B["Import<br/>moteur (07)"]
  B -->|"normaliser + dédoublonner"| C["Document (08)"]
  C -->|"rattacher à son groupe"| D["Série (09)<br/>mu, sigma, tolérance"]
  D -->|"noter le montant"| E{"score ≥ 60 ?"}
  E -->|non| OK["enregistré, normal"]
  E -->|oui| F["Anomalie → Alerte (10)"]
  F -->|"confirmer / rejeter"| G["Retour utilisateur (11)"]
  G -->|"un rejet élargit la tolérance"| D
```

## Les parties

| # | Partie | En une ligne |
|---|---|---|
| 00 | [démarrage rapide](00-demarrage-rapide/) | Installer, se connecter, importer un connecteur, pas à pas avec captures d'écran |
| 01 | [config](01-config/) | Configuration Spring, règles d'accès, contexte du tenant |
| 02 | [security](02-security/) | Jetons JWT, jetons des widgets, chiffrement des mots de passe ERP |
| 03 | [auth](03-auth/) | Connexion et création du jeton |
| 04 | [tenant](04-tenant/) | Le compte (tenant), son lien avec l'ERP, l'activation |
| 05 | [connector](05-connector/) | La définition d'un ERP : accès, SQL, mapping, modèles |
| 06 | [pipeline](06-pipeline/) | Un flux d'import : configuration, planification, test d'un document |
| 07 | [engine](07-engine/) | Le moteur : lire, normaliser, noter · [règles de détection](07-engine/checks.md) |
| 08 | [document](08-document/) | Le document générique et ses statuts |
| 09 | [series](09-series/) | La série : profil statistique, regroupement |
| 10 | [alert](10-alert/) | Quand une anomalie devient une alerte |
| 11 | [feedback](11-feedback/) | Confirmer / rejeter, et l'ajustement de la tolérance |
| 12 | [budget](12-budget/) | Alloué, consommé, prévisions · [onglets de l'écran](12-budget/onglets.md) |
| 13 | [dashboard](13-dashboard/) | Les chiffres et graphiques des tableaux de bord |
| 14 | [widget](14-widget/) | Les widgets intégrés dans un ERP · [lancer la démo](14-widget/demo.md) |
| 15 | [audit](15-audit/) | Le journal d'activité de l'interface |
| 16 | [common](16-common/) | Erreurs HTTP, protections SQL, outils partagés |
| 17 | [tests](17-tests/) | Tester le score d'une facture en direct |
| DB | [base de données](DB/) | Les 15 tables et leurs liens |

## Par où commencer

| Besoin | Lire |
|---|---|
| Lancer l'application la première fois | [00-demarrage-rapide](00-demarrage-rapide/) |
| Comprendre le projet en 15 minutes | Cette page, puis le [guide global](GLOBAL_FEATURES_GUIDE.md) |
| Comprendre la détection | 07 → 09 → 10 → 11 |
| Brancher un ERP | 05 → 04 → 14 |
| Comprendre un chiffre du budget | 12 et [ses onglets](12-budget/onglets.md) |
| Faire une démo | [00-demarrage-rapide](00-demarrage-rapide/), [17-tests](17-tests/) et [14-widget/demo](14-widget/demo.md) |

Toutes les informations viennent du code. Les liens `fichier:ligne` mènent directement au bon endroit.
