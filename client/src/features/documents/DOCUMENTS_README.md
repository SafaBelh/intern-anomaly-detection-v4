# documents — le cache des documents

## En bref

Un document est une ligne de l'ERP (facture, commande…) mise dans une forme commune par le backend. Ce module charge et garde ces documents pour les autres écrans : Explorer, tableaux de bord, pipelines.

## Schéma

```mermaid
flowchart LR
  E["Lignes de l'ERP"] --> B["Backend<br/>normalisation"] --> G["GET /documents"]
  G --> API["documentsApi.js"] --> SL["documentsSlice.js"] --> U["Explorer · tableaux de bord · pipelines"]
```

## Fichiers clés

| Fichier | Rôle |
|---|---|
| `api/documentsApi.js` | Appel `GET /documents` avec filtres et pages |
| `model/documentsSlice.js` | Cache, chargement, erreurs |
| `model/documentSelectors.js` | Lecture pour les écrans |

## Comment ça marche

| Champ | En clair |
|---|---|
| Identifiant | Id du document et clé source |
| Type | Facture, commande, ou autre type configuré |
| Montant | Utilisé par le budget et la détection |
| Date | Date du document |
| Statut | Statut métier, traduit par le connecteur |
| Clé de groupe | La série du document |
| Champs en plus | Valeurs propres à l'ERP, pour l'affichage |

Les documents sont toujours liés à un tenant.

## Exemple

```txt
Ligne ERP :          FACNUM=F-2026-0031  SERFOU=SUP-778  SERMNT=42000  SERDAT=2026-02-10
Document générique : sourceKey=F-2026-0031  supplier=SUP-778  amount=42000  documentDate=2026-02-10
```

Documentation complète : [DOCUMENTATION/08-document](../../../../DOCUMENTATION/08-document/).
