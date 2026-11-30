# 04 — Tenant, lien ERP et activation (`tenant/`)

## En bref

Un **tenant** est à la fois un compte de connexion et une organisation dont on sépare les données. Pour qu'il ait des données, il faut deux choses :
1. un **lien ERP** (`TenantErpConnection`) qui dit « ce tenant, dans cet ERP, s'appelle `inami` » ;
2. une **activation**, qui crée les pipelines à partir des modèles du connecteur, importe les documents et construit les séries.

## Schéma

```mermaid
flowchart LR
  T["<b>Tenant</b><br/>compte + frontière des données"] --> L["<b>TenantErpConnection</b><br/>tenant ⇄ connecteur<br/>+ externalId"]
  C["<b>ErpConnector</b><br/>(partie 05)"] --> L
  L --> J["<b>Job d'activation</b><br/>un sous-job par modèle"]
  J --> D["Pipelines · documents<br/>séries · alertes"]
```

```mermaid
stateDiagram-v2
  [*] --> PENDING: job créé
  PENDING --> RUNNING: le poller le prend (toutes les 5 s)
  RUNNING --> SUCCESS: tous les modèles OK
  RUNNING --> PARTIAL_SUCCESS: une partie OK
  RUNNING --> FAILED: aucun modèle OK
  RUNNING --> PENDING: redémarrage du serveur (reprise)
```

## Fichiers clés

| Fichier | Rôle |
|---|---|
| [`entity/Tenant.java`](../../server/java-backend/src/main/java/com/anomaly/detection/tenant/entity/Tenant.java) | Le compte : `name`, `username`, `password_hash`, `role`, `active`, `automation_enabled` |
| [`service/TenantService.java`](../../server/java-backend/src/main/java/com/anomaly/detection/tenant/service/TenantService.java) | Créer (un ou en masse), modifier, supprimer, lister |
| [`entity/TenantErpConnection.java`](../../server/java-backend/src/main/java/com/anomaly/detection/tenant/entity/TenantErpConnection.java) | Le lien tenant ⇄ connecteur ⇄ `externalId` |
| [`service/TenantActivationService.java`](../../server/java-backend/src/main/java/com/anomaly/detection/tenant/service/TenantActivationService.java) | Vérifie puis crée le job d'activation |
| [`service/TenantActivationWorker.java`](../../server/java-backend/src/main/java/com/anomaly/detection/tenant/service/TenantActivationWorker.java) | Toutes les 5 s, prend les jobs `PENDING` |
| [`service/TenantActivationRunner.java`](../../server/java-backend/src/main/java/com/anomaly/detection/tenant/service/TenantActivationRunner.java) | Fait le travail : pipeline, import, séries, budget |

## Comment ça marche

**Le tenant**
- Créé par l'admin (`POST /api/admin/tenants`) avec un mot de passe fort (8 caractères, majuscule, minuscule, chiffre, caractère spécial). Rôle toujours `TENANT`.
- Import en masse (`POST /api/admin/tenants/bulk`) à partir du JSON du connecteur : un nom déjà existant est simplement réutilisé, sans toucher à son mot de passe.
- La liste par défaut cache les comptes `ADMIN` (`?includeSystem=true` pour les voir).
- `active = false` désactive le compte ; `DELETE` supprime la ligne.

**Le lien ERP** — deux règles d'unicité garanties par la base :

| Règle | En clair |
|---|---|
| `(tenant_id, connector_id)` | un tenant est relié une seule fois à un connecteur |
| `(connector_id, external_id)` | dans un connecteur, un `externalId` appartient à un seul tenant |

Grâce à la deuxième règle, l'`externalId` d'un jeton widget mène toujours à un seul tenant (voir [14](../14-widget/)). Le lien peut aussi porter une base source propre au tenant (`source_jdbc_*`, chiffré) et des regroupements propres (`group_by_overrides_json`).

**L'activation**
1. Contrôles avant tout : le connecteur existe, il a des modèles activés, l'`externalId` existe dans l'ERP, les modèles sont valides.
2. Un job parent + un sous-job par modèle activé, au statut `PENDING`.
3. Le worker les prend toutes les 5 s ; **3 activations au plus en même temps** (file d'attente de 1000).
4. Pour chaque modèle : créer ou retrouver le pipeline, importer, construire les séries, noter les documents, puis activer et planifier le pipeline.
5. Une fois par job : import des allocations budgétaires.
6. Statut final : `SUCCESS`, `PARTIAL_SUCCESS` ou `FAILED`, recopié sur le lien ERP.

À noter :
- Réactiver un tenant met à jour ses pipelines sans les dupliquer. Un pipeline qui a déjà tourné n'est pas réimporté (ses compteurs affichent 0).
- Si le serveur redémarre pendant une activation, les jobs `RUNNING` repassent en `PENDING` et reprennent là où ils en étaient.
- `POST /{id}/retry` remet en file seulement les modèles en échec.

**Routes**

| Route | Rôle |
|---|---|
| `/api/admin/tenants` | CRUD des tenants |
| `/api/admin/tenant-activations/bulk` | Activer plusieurs tenants d'un connecteur |
| `/api/admin/tenant-activations/{id}` · `/status` · `/{id}/retry` | Suivre et relancer |
