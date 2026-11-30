# 11 — Retour utilisateur (`feedback/`)

## En bref

Quand une personne décide sur une alerte, la décision est enregistrée. Si elle dit **« faux positif »** (`REJECTED`), le système **élargit la tolérance de la série**, pour ne pas reposer la même question la prochaine fois. C'est la boucle d'apprentissage du produit : une règle simple, pas du machine learning.

## Schéma

```mermaid
flowchart TD
  ENG["Le moteur note un document<br/>avec la tolérance de la série"] --> AL["Alerte PENDING"]
  AL --> USER{"Décision"}
  USER -->|CONFIRMED| C["Vrai problème<br/>tolérance inchangée"]
  USER -->|IGNORED| I["Vu<br/>tolérance inchangée"]
  USER -->|REJECTED| R["Faux positif<br/>la tolérance s'élargit"]
  R --> SER["Série mise à jour"]
  SER -->|"exécution suivante"| ENG

  classDef learn fill:#dcfce7,stroke:#16a34a,color:#052e16
  class R,SER learn
```

## Fichiers clés

| Fichier | Rôle |
|---|---|
| [`service/FeedbackService.java`](../../server/java-backend/src/main/java/com/anomaly/detection/feedback/service/FeedbackService.java) | La transaction et le calcul de la nouvelle tolérance |
| [`entity/Feedback.java`](../../server/java-backend/src/main/java/com/anomaly/detection/feedback/entity/Feedback.java) | La table `ai_feedback` (décision + tolérance avant / après) |
| `web/FeedbackController.java` | `POST /feedback/{alertId}`, `GET /feedback/log` |
| `web/AdminFeedbackController.java` | `/admin/feedbacks` : historique de tous les tenants |

## Comment ça marche

**Une décision met à jour 4 tables en une transaction** : l'alerte (nouveau statut), l'anomalie (`TREATED`), la série (tolérance), et une ligne `ai_feedback` avec l'ancienne et la nouvelle tolérance. Une alerte ne peut être décidée qu'une fois.

**Deux tolérances différentes**

| Tolérance | Élargie par | Sens |
|---|---|---|
| `tolerance_days` | rejet d'une alerte `MISSING` | combien de jours de retard on accepte |
| `tolerance_pct` | rejet des autres types | de combien un montant peut s'écarter de μ |

**Rejet d'une alerte `MISSING`** — nouvelle tolérance = `max(retard réel, ancienne tolérance)`. Exemple : attendu le 1er juin, rejeté le 25 juin → 24 jours.

**Rejet d'une alerte de montant**
- Écart = `|montant − μ| / μ × 100`.
- Nouvelle tolérance = l'écart, **plafonné à 200 %**, et jamais plus petite que l'ancienne.
- Si l'écart ne peut pas être calculé, la tolérance grandit de 5 %.
- Le document redevient `ACTIVE` (il était normal).

**Confirmer ou ignorer** — la tolérance ne change pas ; le document passe `TREATED` (raison `CONFIRMED_ANOMALY` ou `USER_IGNORED`).

**Exemple**

| Étape | Tolérance | Événement | Résultat |
|---|---|---|---|
| Départ | 10 % | μ = 1 000 € | — |
| Import | 10 % | facture de 1 180 € (+18 %) | alerte |
| Décision | **18 %** | rejetée : « renouvellement annuel » | tolérance passe à 18 % |
| Import | 18 % | facture de 1 150 € (+15 %) | pas d'alerte |
| Import | 18 % | facture de 1 300 € (+30 %) | alerte |
| Décision | 18 % | confirmée : « surfacturation » | tolérance inchangée |

La table `ai_feedback` garde tout cet historique : on peut toujours voir comment la tolérance d'une série a évolué.

**Routes**

| Route | Rôle |
|---|---|
| `POST /api/feedback/{alertId}` | Envoyer une décision `{decision, comment}` |
| `GET /api/feedback/log` | Historique du tenant, filtrable par pipeline |
| `GET /api/admin/feedbacks` · `/tenant/{id}` | Historique admin |
| `POST /api/widgets/feedback/{alertId}` | Décision depuis un widget ERP |
