# 10 — Alerte (`alert/`)

## En bref

Une **anomalie** est un écart enregistré par le moteur. Une **alerte** est une anomalie assez importante pour qu'une personne prenne une décision. `alert/` décide quelles anomalies deviennent des alertes, en évitant de répéter la même alerte pour un même problème. Les alertes viennent aussi du budget (dépassements).

## Schéma

```mermaid
flowchart TD
  ANO["Anomalie"] --> G1{"Score ≥ 60 ?<br/>(ou pas de score)"}
  G1 -->|non| NO1["Pas d'alerte<br/>l'anomalie reste visible"]
  G1 -->|oui| G2{"Une alerte est déjà ouverte<br/>sur ce sujet, dans la fenêtre ?"}
  G2 -->|oui| NO2["Pas de nouvelle alerte"]
  G2 -->|non| NEW["Alerte créée<br/>status = PENDING"]
  NEW --> USER["Décision de l'utilisateur<br/>(partie 11)"]
```

```mermaid
stateDiagram-v2
  [*] --> PENDING
  PENDING --> CONFIRMED: vrai problème
  PENDING --> REJECTED: faux positif → la tolérance s'élargit
  PENDING --> IGNORED: vu, pas d'action
```

## Fichiers clés

| Fichier | Rôle |
|---|---|
| [`service/AlertService.java`](../../server/java-backend/src/main/java/com/anomaly/detection/alert/service/AlertService.java) | Seuil, anti-doublon, création, enrichissement |
| [`entity/Alert.java`](../../server/java-backend/src/main/java/com/anomaly/detection/alert/entity/Alert.java) | La table `ai_alerts` |
| [`repository/AlertRepository.java`](../../server/java-backend/src/main/java/com/anomaly/detection/alert/repository/AlertRepository.java) | Requêtes filtrées et contrôles d'existence |
| `web/AlertController.java` | `/alerts` : alertes du tenant |
| `web/AdminAlertController.java` | `/admin/alerts` : tous les tenants |

## Comment ça marche

**Les types d'alerte**

| Type | Origine | Lié à un document ? |
|---|---|---|
| `AMOUNT` | montant hors norme | oui |
| `RHYTHM_EXTRA` | document arrivé trop tôt | oui |
| `MISSING` | document attendu absent | non |
| `VOLUME_SPIKE` | pic de volume | non |
| `BUDGET_MONTHLY_OVERRUN`, `BUDGET_ANNUAL_OVERRUN` | dépassement de budget | non |

**Le seuil** — `detection.alert-score-threshold = 60`. Une alerte est créée si **score ≥ 60**. Une anomalie sans score (cas du budget) donne aussi une alerte.

**Deux façons de créer**

| Méthode | Pour quoi | Comment |
|---|---|---|
| `createBatch` | les anomalies liées à un document, en grand nombre (import) | une transaction, une requête anti-doublon, un enregistrement en lot |
| `createIfNeeded` | une seule anomalie, avec ou sans document (manquant, volume, budget, saisie manuelle) | contrôle anti-doublon par série |

**L'anti-doublon**
- Fenêtre = **2 × l'écart médian** de la série (30 jours si la série n'a pas encore de rythme).
- `AMOUNT` : une alerte par document.
- `RHYTHM_EXTRA` : en plus, même montant + même date = même événement (utile quand l'ERP réémet une facture), y compris s'il a déjà été rejeté.
- `MISSING` : une alerte ouverte par série.

**Affichage** — la liste des alertes est enrichie avec le nom de la série en 2 requêtes, quelle que soit la taille de la page. Par défaut, `GET /api/alerts` renvoie les alertes `PENDING`.

**Qui voit quoi**

| Chemin | Accès |
|---|---|
| `/api/alerts` | `TENANT` ou `ADMIN`, limité au tenant |
| `/api/admin/alerts` | `ADMIN`, tous les tenants (via `AdminService`) |
| `/api/widgets/alerts` | jeton ERP, limité au connecteur + `externalId` (voir [14](../14-widget/)) |
