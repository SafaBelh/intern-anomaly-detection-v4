# explorer — chercher et consulter les documents

## En bref

L'Explorer est un tableau pour chercher et consulter les documents d'un tenant. Il permet aussi d'ajouter un document à la main, avec une aide qui propose les valeurs à partir d'un fichier.

## Schéma

```mermaid
flowchart LR
  V["ExplorerView.jsx"] --> TB["ExplorerToolbar.jsx<br/>recherche, filtres"]
  V --> D["module documents"] --> T["ExplorerDocumentTable.jsx"]
  V --> M["ManualDocumentModal.jsx"] --> O["ocrExtraction.js"]
```

## Fichiers clés

| Fichier | Rôle |
|---|---|
| `pages/ExplorerView.jsx` | La page : filtres et tableau |
| `pages/ExplorerToolbar.jsx` | Recherche, filtres, actions |
| `pages/ExplorerDocumentTable.jsx` | Le tableau des documents |
| `pages/explorerRecordUtils.js` | Prépare chaque ligne pour l'affichage |
| `components/ManualDocumentModal.jsx` | Ajout manuel d'un document |
| `components/ocrExtraction.js` | Propose les champs à partir d'un fichier |
| `model/ExplorerConstants.js` | Constantes de l'écran |

## Comment ça marche

- Les documents viennent du module `documents`.
- Chaque ERP peut avoir des champs en plus différents : le tableau les affiche s'ils existent.
- Les valeurs proposées à partir d'un fichier sont vérifiées par la personne avant l'enregistrement.

## Exemple

```txt
Recherche du fournisseur SUP-778
→ les documents du tenant s'affichent
→ ouverture de la facture F-2026-0031 : montant, date, statut + champs de l'ERP
```

Documentation complète : [DOCUMENTATION/08-document](../../../../DOCUMENTATION/08-document/).
