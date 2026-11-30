# audit — le journal d'activité

## En bref

Ce module garde côté interface les entrées du journal d'activité : qui a fait quoi, sur quel objet, et quand.

## Schéma

```mermaid
flowchart LR
  A["Action d'un utilisateur"] --> B["Journal backend"]
  B --> ACT["auditActions.js"] --> SL["auditSlice.js"] --> UI["Écrans qui l'affichent"]
```

## Fichiers clés

| Fichier | Rôle |
|---|---|
| `model/auditActions.js` | Charger les entrées du journal |
| `model/auditSlice.js` | Stocker les entrées, le chargement, les erreurs |

## Comment ça marche

| Notion | En clair |
|---|---|
| Entrée | Un événement enregistré, en lecture seule |
| Acteur | La personne ou le système qui a agi |
| Cible | L'objet touché : connecteur, tenant, pipeline, alerte |

## Exemple

```txt
Acteur : admin
Action : mise à jour de la configuration des widgets
Cible  : connecteur GTI
Date   : 2026-07-08 11:42
```

Documentation complète : [DOCUMENTATION/15-audit](../../../../DOCUMENTATION/15-audit/).
