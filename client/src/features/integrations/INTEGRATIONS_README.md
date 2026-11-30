# integrations — les connecteurs ERP

## En bref

Ici l'admin crée un connecteur : la définition d'un ERP. Il teste la connexion, explore le schéma, écrit le SQL d'adaptateur, configure les pipelines et le budget, lie les tenants, puis déploie.

Le connecteur traduit les tables de l'ERP vers le document générique d'AnomalyIQ.

## Schéma

```mermaid
flowchart LR
  ID["Identité"] --> CO["Connexion"] --> SC["Schéma"] --> SQL["SQL d'adaptateur"]
  SQL --> PI["Pipelines"] --> BU["Budget"] --> TE["Tenants"] --> DE["Déploiement"]
  DE --> BK["Le backend crée<br/>les pipelines des tenants"]
```

## Fichiers clés

| Fichier | Rôle |
|---|---|
| `pages/IntegrationsView.jsx` | La page : catalogue et assistant |
| `api/IntegrationAdminApi.js` | Connecteurs, aperçu SQL, analyse des regroupements, activation |
| `api/connectorApi.js` | Passe de l'état de l'assistant au format du backend, et inversement |
| `components/wizard/ConnectorWizardModal.jsx` | L'assistant de connecteur |
| `components/adapter/AdapterSqlWorkbench.jsx` | Éditeur et aperçu du SQL d'adaptateur |
| `components/pipelines/PipelinesStep.jsx` | Modèles de pipelines et mapping des champs |
| `components/budget/BudgetStep.jsx` | Modèle de budget et axes |
| `components/tenants/TenantsStep.jsx` | Liaison, import et activation des tenants |
| `components/profiler/` | Analyse avancée des regroupements de séries |
| `model/PipelineValidation.js` | Règles de validation des pipelines |
| `utils/connectorImport*.js` | Import d'un connecteur en JSON |

## Comment ça marche

| Notion | En clair |
|---|---|
| SQL d'adaptateur | Un `SELECT` en lecture seule qui sort le format générique depuis les tables de l'ERP |
| Modèle de pipeline | Pipeline type, gardé sur le connecteur, copié pour chaque tenant |
| Mapping | Colonne de l'ERP → champ générique (montant, date, fournisseur…) |
| Activation | Le backend crée les pipelines d'un tenant à partir du connecteur |

- L'aperçu SQL est exécuté et borné par le backend (`/admin/connectors/adapter-preview`).
- La clé privée des widgets reste chez l'ERP. Le connecteur garde seulement la clé publique.

## Exemple

```txt
Admin colle un SELECT sur les tables de factures AskGo
→ aperçu : colonnes + premières lignes
→ il indique : montant = SERMNT, date = SERDAT, fournisseur = SERFOU
```

Documentation complète : [DOCUMENTATION/05-connector](../../../../DOCUMENTATION/05-connector/).
