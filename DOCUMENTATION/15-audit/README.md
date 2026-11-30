# 15 — Journal d'activité (`audit/`)

## En bref

Le journal d'activité garde une trace des actions faites dans l'interface (par exemple « alerte confirmée », « pipeline lancé »), pour qu'un utilisateur puisse revoir ce qu'il a fait récemment. Ce sont les écrans React qui envoient les entrées. Pour la trace détaillée de chaque import (ligne par ligne), c'est le journal des exécutions `ai_pipeline_run_logs` (voir [07](../07-engine/)).

## Schéma

```mermaid
flowchart LR
  UI["Écrans React<br/>Alertes · Anomalies · Explorateur · Pipelines"] -->|"POST /api/audit<br/>{action, detail, actor}"| C["AuditLogController"]
  C --> DB[("ai_audit_logs")]
  DB -->|"GET /api/audit"| C
  C -->|"admin : tout<br/>tenant : ses entrées"| UI
```

## Fichiers clés

| Fichier | Rôle |
|---|---|
| [`entity/AuditLog.java`](../../server/java-backend/src/main/java/com/anomaly/detection/audit/entity/AuditLog.java) | Une entrée du journal |
| [`AuditLogRepository.java`](../../server/java-backend/src/main/java/com/anomaly/detection/audit/AuditLogRepository.java) | Lecture par tenant ou globale |
| [`web/AuditLogController.java`](../../server/java-backend/src/main/java/com/anomaly/detection/audit/web/AuditLogController.java) | `POST /audit`, `GET /audit` |
| `client/src/features/audit/model/auditActions.js` | Envoi des entrées depuis l'interface (`addAuditEntry`) |

## Comment ça marche

**Une entrée**

| Colonne | Contenu |
|---|---|
| `action` | ce qui a été fait (obligatoire, 255 caractères) |
| `detail` | précision libre (1 000 caractères) |
| `actor` | l'utilisateur, envoyé par l'interface |
| `tenant_id` | le tenant de la requête (`TenantContext`) |
| `created_at` | date et heure |

- Les textes trop longs sont coupés à la taille de la colonne.
- `GET /api/audit` : un admin voit toutes les entrées, un tenant voit les siennes. Tri du plus récent au plus ancien, 100 par page.
- Les écrans qui envoient des entrées : `AlertsView`, `AnomaliesView`, `AnomalyList`, `ExplorerView`, `ExplorerToolbar`, `PipelinesView`.
