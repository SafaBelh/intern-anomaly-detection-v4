# tenants — les comptes et leur lien ERP

## En bref

Un tenant est le compte d'une organisation cliente. Cet écran permet à l'admin de créer les tenants, de les relier à un connecteur ERP, de régler leur source de données, puis de les activer.

## Schéma

```mermaid
flowchart LR
  A["Admin"] --> V["TenantsView.jsx"]
  V --> F["Créer / modifier un tenant"]
  V --> C["TenantErpConnection"]
  C --> S["TenantSourceDbForm<br/>source de données"]
  C --> AC["Activer"] --> J["Le backend crée<br/>les pipelines"] --> D["TenantPipelineDrawer"]
```

## Fichiers clés

| Fichier | Rôle |
|---|---|
| `api/tenantsApi.js` | `/admin/tenants`, liaisons ERP, source, activation, actions groupées |
| `pages/TenantsView.jsx` | La page |
| `pages/TenantsList.jsx` | La liste des tenants |
| `pages/TenantPipelineDrawer.jsx` | Les pipelines d'un tenant |
| `components/TenantForm.jsx` | Création et modification |
| `components/TenantErpConnection.jsx` | Le lien avec le connecteur |
| `components/TenantCredentialsPanel.jsx` | Les identifiants |
| `components/TenantSourceDbForm.jsx` | La base source du tenant |
| `model/tenantsSlice.js` · `tenantActions.js` · `tenantSelectors.js` | État Redux |

## Comment ça marche

| Notion | En clair |
|---|---|
| Tenant | Le compte dans AnomalyIQ (son id interne) |
| External id | L'identifiant du même client dans l'ERP |
| Liaison | Tenant + connecteur + source |
| Activation | Le backend crée les pipelines du tenant. Son statut fait foi |

Les identifiants de connexion ne s'affichent jamais dans les messages ni les journaux.

## Exemple

```txt
Tenant « INAMI » ↔ connecteur askgo, external id = inami
→ activation → pipelines Factures et Commandes créés
```

Documentation complète : [DOCUMENTATION/04-tenant](../../../../DOCUMENTATION/04-tenant/).
