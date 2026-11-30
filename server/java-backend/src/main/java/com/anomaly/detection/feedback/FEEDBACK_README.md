# feedback — les décisions sur les alertes

## Ce que fait ce module

Quand une personne regarde une alerte, elle peut **décider** : confirmer que c'est un vrai problème, ou l'écarter, avec un commentaire si besoin. `feedback` enregistre cette décision, applique le statut à l'alerte et garde un historique. C'est la boucle humaine qui ferme une alerte, depuis l'application comme depuis les widgets.

```mermaid
flowchart LR
  U["Utilisateur / widget"] -->|"POST /feedback/{alertId}"| FS[FeedbackService.process]
  FS --> A["met à jour le statut de l'alerte"]
  FS --> L[(historique Feedback)]
  L -->|"GET /feedback/log"| UI["historique des décisions"]
```

## Endpoints

Tous sous `/api`. `/feedback` est limité au tenant ; `/admin/feedbacks` demande le rôle `ADMIN`.

### `FeedbackController` — `/feedback` (tenant)

| Méthode | Chemin | Paramètres / Corps | Renvoie | Rôle |
|---|---|---|---|---|
| POST | `/api/feedback/{alertId}` | `{ decision (AlertStatus), comment }` | `FeedbackDTO` | Enregistre une décision sur une alerte et l'applique. |
| GET | `/api/feedback/log` | `pipelineId`, page | `Page<FeedbackDTO>` | L'historique des décisions. |

### `AdminFeedbackController` — `/admin/feedbacks` (`ADMIN`)

| Méthode | Chemin | Renvoie | Rôle |
|---|---|---|---|
| GET | `/api/admin/feedbacks` | `Page<FeedbackDTO>` | Toutes les décisions, tous tenants confondus. |
| GET | `/api/admin/feedbacks/tenant/{tenantId}` | `Page<FeedbackDTO>` | Les décisions d'un tenant. |

## Fonctions importantes

| Fonction | Rôle |
|---|---|
| `FeedbackService.process(alertId, decision, comment)` | Enregistre la décision, met à jour le statut de l'alerte, renvoie le `FeedbackDTO`. |
| `FeedbackService.getLog(pipelineId, pageable)` | L'historique des décisions du tenant. |

## Fichiers

```txt
feedback/
  dto/FeedbackDTO, entity/Feedback, mapper/FeedbackMapper, repository/FeedbackRepository
  service/FeedbackService
  web/FeedbackController, AdminFeedbackController
```

Le même `FeedbackService.process` sert aussi l'endpoint de décision des widgets (voir [widget](../widget/WIDGET_README.md)).

Documentation complète : [DOCUMENTATION/11-feedback](../../../../../../../../../DOCUMENTATION/11-feedback/).
