# pipelines — les flux d'import

## En bref

Un pipeline est un tapis roulant : il lit les données d'un connecteur, les transforme en documents génériques, construit les séries et lance la détection. Cet écran sert à créer, régler, lancer et suivre les pipelines.

## Schéma

```mermaid
flowchart LR
  CF["Configuration"] --> SO["Source"] --> DO["Documents"]
  DO --> MA["Mapping"] --> SE["Séries"] --> DE["Détection"] --> AL["Alertes + rapport"]
```

Pour un pipeline existant, la fenêtre de configuration modifie seulement le nom, la description, la planification et les tolérances (`PUT /pipelines/{id}/settings`). La source, le SQL et le mapping restent inchangés.

## Fichiers clés

| Fichier | Rôle |
|---|---|
| `api/pipelinesApi.js` | Création, réglages, mapping, source, exécution, séries |
| `api/PipelineWorkspaceApi.js` | Données de l'espace de travail : documents, séries, prévisions |
| `pages/PipelinesView.jsx` | La liste des pipelines |
| `components/card/PipelineCard.jsx` | Le résumé d'un pipeline |
| `components/config/PipelineConfigForm.jsx` | Réglages d'un pipeline existant |
| `components/config/PipelineConfigCreateView.jsx` | Création, avec la source |
| `components/config/usePipelineConfigSave.js` | Choisit l'enregistrement complet ou les réglages seuls |
| `components/steps/PipelineAlgorithmSettingsStep.jsx` | Les tolérances |
| `components/runReport/PipelineRunReportDrawer.jsx` | L'historique des exécutions |
| `components/ml/MLContent.jsx` | Le résumé statistique |
| `pages/PipelineWorkspaceView/` | L'espace de travail, étape par étape |
| `model/pipelinesSlice.js` | Le cache des pipelines |

## Comment ça marche

| Notion | En clair |
|---|---|
| Mapping | Champ de la source → champ du document |
| Série | Groupe de documents qui ont une normale commune |
| Tolérance % | Écart de montant accepté |
| Tolérance jours | Écart de date accepté |

Quand l'admin ouvre le pipeline d'un tenant, l'appel garde `adminTenantId`.

## Exemple

```txt
Pipeline « Factures » du tenant inami, chaque nuit
→ 1 200 documents importés → 35 séries → 12 anomalies → 4 alertes
```

Documentation complète : [DOCUMENTATION/06-pipeline](../../../../DOCUMENTATION/06-pipeline/).
