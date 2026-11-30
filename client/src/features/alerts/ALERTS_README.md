# alerts — le centre d'alertes

## En bref

Une alerte est une anomalie assez sérieuse pour qu'une personne décide quoi faire. Cet écran liste les alertes du tenant, permet de les filtrer, de changer leur statut et d'envoyer une décision.

## Schéma

```mermaid
flowchart LR
  API["alertsApi.js"] --> ACT["alertActions.js"] --> SL["alertsSlice.js"]
  SL --> V["AlertsView.jsx"] --> C["AlertCard.jsx"]
  C -->|"changer le statut"| S["PATCH /alerts/{id}/status"]
  C -->|"décision"| F["POST /feedback/{id}"]
```

## Fichiers clés

| Fichier | Rôle |
|---|---|
| `api/alertsApi.js` | Appels `/alerts`, `/alerts/{id}/status`, `/feedback/{id}` |
| `model/alertActions.js` | Actions Redux : charger, mettre à jour |
| `model/alertsSlice.js` | Cache des alertes et état de chargement |
| `model/alertSelectors.js` | Lecture des alertes pour les composants |
| `pages/AlertsView.jsx` | La page : filtres et liste |
| `components/AlertCard.jsx` | Une alerte, avec ses actions |
| `components/alertViewUtils.js` | Libellés, couleurs, formats |

## Comment ça marche

- Le backend crée l'alerte et calcule son score. L'écran l'affiche.
- Les statuts viennent du backend.
- Pour l'admin, `adminTenantId` devient l'en-tête `X-Tenant-ID` dans `apiClient`.

## Exemple

```txt
Facture : 42 000 EUR · normale de la série : 8 000 – 12 000 EUR
→ anomalie (montant trop élevé) → alerte
→ la personne confirme ou rejette, avec un commentaire
```

Documentation complète : [DOCUMENTATION/10-alert](../../../../DOCUMENTATION/10-alert/).
