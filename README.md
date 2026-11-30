# AnomalyIQ

> 🚀 **Première fois ici ? Commencer par le [démarrage rapide](DOCUMENTATION/00-demarrage-rapide/)** : lancer l'appli avec Docker et suivre deux démos complètes (AskGo et GroundTruth : connecteur → tenants → pipelines → séries → anomalies → alertes → budget), avec une capture d'écran par étape.

**Une plateforme multi-tenant qui détecte les anomalies dans les documents récurrents (factures, commandes) et suit la consommation du budget, pour n'importe quel ERP, sans écrire en dur une seule colonne propre à un ERP.**

AnomalyIQ lit les documents de l'ERP d'une organisation, apprend la forme « normale » de chaque flux récurrent, et signale ce qui ne colle pas : montant inhabituel, doublon, document attendu qui n'arrive pas, volume ou rythme inhabituel. Il calcule aussi le suivi budgétaire : combien de chaque ligne de budget est engagé, facturé, et encore disponible.

---

## 1. À quoi ça sert

Une équipe finance reçoit des milliers de documents par mois : les mêmes fournisseurs, les mêmes lignes de budget, les mêmes rythmes. Dans ce flux, certains documents comptent vraiment : une facture deux fois plus chère que d'habitude, un doublon, une facture mensuelle qui n'arrive pas, une ligne de budget sur le point de déborder.

AnomalyIQ construit un **profil statistique par série** (un groupe de documents qui vont ensemble, par exemple un fournisseur sur un axe budgétaire) et note chaque nouveau document par rapport à ce profil. Un document qui sort de la tolérance devient une **anomalie** ; une anomalie assez importante devient une **alerte**, qu'une personne confirme ou rejette.

## 2. Qui l'utilise

| Rôle | Ce qu'il fait |
|---|---|
| **Admin de la plateforme** | Branche les ERP (connecteurs, SQL d'adaptateur), puis active les tenants. |
| **Tenant** (équipe finance) | Suit les pipelines, traite les anomalies et les alertes, analyse le budget. |
| **ERP externe** | Intègre des *widgets* AnomalyIQ (alertes, anomalies, score) dans ses propres écrans, en quelques lignes de HTML. |

## 3. Le principe

AnomalyIQ est **piloté par la configuration** et s'adapte à tout ERP. Un *connecteur* fait correspondre le schéma de chaque ERP à un **document générique**, et un seul moteur de détection traite tous les documents.

```mermaid
flowchart LR
  ERP["ERP<br/>JDBC / API / CSV"] --> Conn["Connecteur + SQL d'adaptateur<br/>schéma ERP → document générique"]
  Conn --> Pipe["Pipeline<br/>propre au tenant"]
  Pipe --> Doc["Documents"]
  Doc --> Ser["Séries<br/>moyenne · écart-type · rythme · saisonnalité"]
  Ser --> Ano["Anomalies"] --> Alt["Alertes"]
  Doc --> Bud["Budget"]
  Alt --> UI["Interface React + widgets"]
  Bud --> UI
```

## 4. L'architecture

```mermaid
flowchart TD
  subgraph Frontend ["client/ — React 19 + Vite"]
    UI["Interface admin et tenant<br/>en français"]
  end
  subgraph Backend ["server/java-backend/ — Spring Boot 4 / Java 25"]
    API["API REST /api"]
    ENG["Moteur de détection"]
    PY["Scripts Python de score<br/>bibliothèque standard"]
    API --- ENG --- PY
  end
  DB[("PostgreSQL<br/>schéma géré par Flyway")]
  UI -->|"HTTPS /api"| API
  ENG --> DB
```

- **Backend** : un monolithe modulaire multi-tenant. Tous les tenants partagent une base, séparés par `tenant_id`. Les calculs de détection tournent dans de petits scripts Python. Le backend sert aussi le fichier des widgets.
- **Frontend** : une application React. L'interface est en **français**. Elle affiche ce que calcule le backend.

## 5. Le contenu du dépôt

```txt
├─ client/                 Frontend React              → client/README.md
├─ server/java-backend/    Backend Spring Boot         → server/java-backend/README.md
├─ DOCUMENTATION/          Documentation complète      → DOCUMENTATION/README.md
├─ widget-demo/            Faux ERP pour tester les widgets
├─ docker/                 Fichiers Docker (init des bases)
├─ docker-compose.yml      Lancement complet en local (base + backend + frontend)
├─ DOCKER.md               Guide Docker
└─ README.md               Cette page
```

## 6. Technologies

| Couche | Technologie |
|---|---|
| Framework backend | Spring Boot 4, Java 25 |
| Persistance | Spring Data JPA + PostgreSQL, migrations Flyway |
| Mapping / JSON | MapStruct, Jackson 3 |
| Sécurité | Spring Security + JWT |
| Moteur de détection | Scripts Python 3 (bibliothèque standard uniquement) |
| Frontend | React 19, Vite 8 |
| État / routage | Redux Toolkit, React Router |
| Styles | CSS Modules + design tokens |
| Graphiques / icônes | Recharts, Lucide |

## 7. Lancer le projet

### Option A — Docker (tout en une commande)

Pas besoin d'installer Java, Node, Python ou PostgreSQL. Détails dans **[DOCKER.md](DOCKER.md)**.

```powershell
copy server\.env.example server\.env     # puis remplir DB_PASSWORD, JWT_SECRET, ENCRYPTION_KEY, ADMIN_PASSWORD
docker compose --env-file ./server/.env up -d --build
```

- Frontend → http://localhost:3000
- Backend → http://localhost:8080/api
- Se connecter avec `admin` (mot de passe = `ADMIN_PASSWORD`).

### Option B — Lancer chaque partie à la main

1. **PostgreSQL** : créer une base `anomaly_db`.
2. **Backend** : dans `server/java-backend/`, définir les variables d'environnement (voir son README), puis `mvn spring-boot:run`. Flyway crée le schéma au démarrage.
3. **Frontend** : dans `client/`, `npm install` puis `npm run dev` (Vite redirige `/api` vers `localhost:8080`).

## 8. Le vocabulaire

| Terme | Sens |
|---|---|
| **Connecteur** | La configuration qui dit comment atteindre et lire un ERP (connexion, schéma, rôles des colonnes, modèles de pipeline, clé des widgets). |
| **SQL d'adaptateur** | La requête qui transforme les tables de l'ERP en documents génériques. Elle tourne sur la base source. |
| **Pipeline** | Un flux d'import propre à un tenant : source, planification, mapping, curseur d'import, détection. |
| **Document** | Le type d'enregistrement unique. `record_type` (`INVOICE` / `COMMANDE` / `OTHER`) distingue les factures des commandes, sans table à part. |
| **Série** | Le profil statistique d'un groupe de documents. Cycle : **LEARNING** (< 3 documents) → **READY** (notée) → **DORMANT** (inactive depuis 3 ans). |
| **Contrôles** | Règles de détection par pipeline : AMOUNT, DUPLICATE, MISSING, VOLUME, RHYTHM. |
| **Anomalie / alerte** | Chaque écart est enregistré comme anomalie ; à partir d'un score de 60, il devient une **alerte**. |
| **Pointeur budgétaire** | Une clé métier stable comme `centre=30\|article=300`, construite à partir des axes configurés sur le connecteur. |
| **Tenant** | Une organisation. Tous les tenants partagent la base, séparés par `tenant_id`. |
| **Widget** | Un composant qu'un ERP externe affiche dans ses pages, authentifié par un jeton court signé par l'ERP. |

## 9. Pour aller plus loin

| Pour… | Lire |
|---|---|
| Lancer l'appli et faire les démos | [Démarrage rapide](DOCUMENTATION/00-demarrage-rapide/) |
| Comprendre tout le backend, partie par partie | [DOCUMENTATION/README.md](DOCUMENTATION/README.md) |
| Avoir la carte du code en une page | [Guide global](DOCUMENTATION/GLOBAL_FEATURES_GUIDE.md) |
| Comprendre le budget et ses onglets | [12-budget](DOCUMENTATION/12-budget/) · [onglets](DOCUMENTATION/12-budget/onglets.md) |
| Intégrer les widgets dans un ERP | [14-widget](DOCUMENTATION/14-widget/) · [démo](DOCUMENTATION/14-widget/demo.md) |
| Les modules backend, leur lancement et leurs API | [`server/java-backend/README.md`](server/java-backend/README.md) |
| La structure du frontend | [`client/README.md`](client/README.md) |
| Les jeux de données de test | [`server/java-backend/DataTest/README.md`](server/java-backend/DataTest/README.md) |

## 10. Règles du projet

- **La configuration plutôt que le code** : aucun nom de colonne métier d'un ERP écrit en dur dans les services ou les composants ; ils viennent de la configuration du connecteur.
- **Le backend fait les calculs** : totaux du budget, prévisions et scores sont calculés côté serveur ; l'interface les affiche.
- **Interface en français** : les libellés et le vocabulaire métier restent en français.
