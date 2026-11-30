# Lancer AnomalyIQ avec Docker

Ce guide est pour un **PC où seul Docker Desktop est installé** : pas besoin de PostgreSQL, Java, Maven, Node, npm, Python ou nginx. Docker construit et lance toute l'application à partir du code du dépôt.

Pour suivre les démos pas à pas avec captures d'écran : [démarrage rapide](DOCUMENTATION/00-demarrage-rapide/).

---

## Ce qu'on obtient

| Service | Ce que c'est | URL / port |
|---|---|---|
| `frontend` | L'application React (nginx) | http://localhost:3000 |
| `backend` | API Spring Boot + moteur de détection Python | http://localhost:8080/api |
| `db` | PostgreSQL : la base de l'appli **et** les bases sources de démo `askgo` et `gt_source` (GroundTruth) | localhost:5432 (ou `DB_HOST_PORT`) |
| `oracle` *(optionnel)* | Base source Oracle, seulement pour tester le connecteur Oracle | localhost:1521 |

```mermaid
flowchart LR
  B["Navigateur"] -->|":3000"| F["frontend<br/>nginx + React"]
  F -->|"/api"| BE["backend<br/>Spring Boot + Python"]
  BE --> DB[("db — PostgreSQL<br/>anomaly_db · askgo · gt_source")]
  BE -.->|"optionnel"| OR[("oracle")]
```

## Le principe

AnomalyIQ est une **plateforme multi-tenant** qui se connecte à la base de l'ERP d'une organisation, apprend le comportement normal de chaque série de documents (factures, commandes) et signale les anomalies.

- L'opérateur crée un **connecteur** vers une source de données, déploie un ou plusieurs **tenants**, et le moteur importe et note leurs documents.
- Chaque ERP peut aussi intégrer des **widgets** (Alertes / Anomalies / Score) dans *sa propre* application, authentifiés par un jeton signé par l'ERP et limités à *ses* données. Le **widget-demo** (plus bas) permet de le voir sur sa machine.

Le dépôt contient des **jeux de données de test** prêts à l'emploi : voir [`server/java-backend/DataTest/README.md`](server/java-backend/DataTest/README.md).

---

## Étape 0 — Démarrer Docker

Ouvrir **Docker Desktop** et attendre qu'il indique que le moteur tourne.

## Étape 1 — Récupérer le projet

```powershell
git clone https://github.com/SafaBelh/Intern_2026_Anomaly_Detection_All_Services.git
cd Intern_2026_Anomaly_Detection_All_Services
```

(Ou télécharger le ZIP, le décompresser, et ouvrir PowerShell dans le dossier.)

## Étape 2 — Créer `server/.env` (le seul fichier de configuration)

Toute la configuration est dans **un seul** fichier : `server/.env`. Il n'y a pas de `.env` à la racine.

```powershell
copy server\.env.example server\.env
notepad server\.env
```

Valeurs prévues pour un test en local :

```env
DB_NAME=anomaly_db
DB_USERNAME=postgres
DB_PASSWORD=@Heisbytheriver123
ADMIN_PASSWORD=admin123
JWT_SECRET=my-local-development-jwt-secret-key-that-is-secure-and-long-enough-32-bytes-env
ENCRYPTION_KEY=my-local-dev-encryption-key-24chars!!
```

> À noter : ce `DB_PASSWORD` est déjà celui des fichiers de connecteur de démo.

## Étape 3 — Construire et tout démarrer

```powershell
docker compose --env-file ./server/.env up -d --build
```

- `--env-file ./server/.env` indique à Compose où se trouve la configuration.
- **Le premier lancement prend 5 à 15 minutes** : téléchargement des images, construction du backend Java et du frontend, démarrage de PostgreSQL et chargement des données de démo `askgo` et `gt_source`.

## Étape 4 — Vérifier que tout tourne

```powershell
docker compose --env-file ./server/.env ps
docker compose logs -f backend      # attendre "Started AnomalyDetectionApplication", puis Ctrl+C
```

## Étape 5 — Ouvrir et se connecter

- Appli : **http://localhost:3000** → utilisateur **`admin`**, mot de passe = `ADMIN_PASSWORD` (`admin123`).

---

## Utiliser l'appli de bout en bout (données AskGo)

La base source `askgo` (3 organisations : **inami / ordi / kce**) est déjà chargée.

1. **Intégrations → Assistant ERP → « J'ai déjà le JSON — importer »** → choisir `server/java-backend/DataTest/AskGo/askgo_connector.json`.
2. À l'étape de connexion, mettre **`db`** comme hôte dans l'URL JDBC (dans Docker, la base s'appelle `db`) : `jdbc:postgresql://db:5432/askgo`, utilisateur `postgres`, mot de passe = `DB_PASSWORD`.
3. Étape **Tenants** → **Importer fichier** → `askgo_tenants.json`. Les trois tenants `inami / ordi / kce` sont créés et reliés.
4. **Sauvegarder**, puis **Déployer**. Le moteur importe et note les factures de chaque tenant.
5. Explorer **Anomalies**, **Alertes** et **Budget** (changer de tenant dans le sélecteur en haut).

Les autres jeux de données (GroundTruth, GroundTruth-INAMI, import CSV) sont décrits dans [`DataTest/README.md`](server/java-backend/DataTest/README.md). Le détail des écrans est dans le [démarrage rapide](DOCUMENTATION/00-demarrage-rapide/).

---

## Les widgets et le widget-demo

### Les widgets

AnomalyIQ propose trois **widgets intégrables** (**Alertes**, **Anomalies** et **Score**) sous forme de web components. Un ERP ajoute un `<script>` et une balise dans *sa propre* application, et ses utilisateurs voient leurs données AnomalyIQ sans se connecter à AnomalyIQ.

### Comment ils restent sûrs et propres à chaque tenant

1. L'ERP possède une **paire de clés RSA**. Il donne sa clé **publique** une fois ; on l'enregistre sur le connecteur.
2. Pour afficher un widget, l'ERP **signe un JWT court** (RS256) avec sa clé **privée**. Le jeton contient `iss` (l'émetteur), `externalId` (lequel de ses tenants) et les `scope` autorisés.
3. AnomalyIQ vérifie le jeton avec la clé **publique** du connecteur et le relie à exactement un tenant : deux tenants d'un même ERP ne voient que leurs propres données.

### Le widget-demo

`widget-demo/` est un petit serveur Node qui **joue le rôle d'un ERP externe**, pour voir les vrais widgets en local. Il :
- possède une **paire de clés de démo** (dans `widget-demo/keys/`) dont la clé publique est déjà dans les connecteurs `askgo` et GroundTruth-INAMI ;
- **signe un JWT** à chaque chargement de page ;
- sert une page qui **intègre le vrai bundle des widgets** fourni par le backend ;
- **relaie `/api`** vers le backend.

### Le lancer (avec Docker seulement, sans installer Node)

D'abord, vérifier que le tenant à afficher est **déployé** dans l'appli (par exemple le tenant `inami` d'AskGo). Puis, à la racine du projet :

```powershell
docker run --rm -it -p 5500:5500 `
  -v "${PWD}/widget-demo:/app" -w /app `
  --add-host host.docker.internal:host-gateway `
  -e ANOMALY_API_BASE=http://host.docker.internal:8080 `
  -e WIDGET_ISSUER=askgo -e WIDGET_EXTERNAL_ID=inami `
  node:20 node sign-and-serve.mjs
```

Ouvrir **http://localhost:5500** : les widgets Alertes / Anomalies / Score s'affichent, avec le thème et l'authentification, et montrent les données du tenant `inami`.

- Pour le tenant GroundTruth-INAMI : enlever les deux lignes `WIDGET_*` (la démo utilise alors `inamigt` / `inamigt`) et déployer ce tenant avant.
- Avec Node installé, on peut se passer de Docker : `cd widget-demo && node sign-and-serve.mjs`.
- Explications complètes : [14-widget/demo.md](DOCUMENTATION/14-widget/demo.md).

### Le Widget Studio

Dans l'appli, **Widgets** (Espace Widgets) permet de régler le thème de chaque widget (couleurs, arrondis, police) et de copier son code d'intégration. L'aperçu utilise des **données d'exemple**.

---

## Consulter les bases de données

**Docker Desktop** : Containers → `db` → onglet **Exec** → `psql -U postgres -d anomaly_db`.

**PowerShell** :

```powershell
docker compose exec db psql -U postgres -d anomaly_db
```

Commandes utiles dans `psql` :

```sql
\l                                                         -- liste des bases (anomaly_db, askgo, gt_source)
\dt                                                        -- tables de la base courante
\c askgo                                                   -- passer sur la base source
select tenant_id, count(*) from epfdet group by tenant_id; -- nombre de lignes inami / ordi / kce
\q
```

Avec un outil graphique (ex. **DBeaver**) : hôte `localhost`, port `5432` (ou `DB_HOST_PORT`), utilisateur `postgres`, mot de passe = `DB_PASSWORD`, bases `anomaly_db`, `askgo` et `gt_source`.

Les fichiers CSV envoyés (pipelines CSV) sont dans le conteneur backend : `docker compose exec backend ls -la /app/uploads`.

---

## Arrêter, relancer, repartir de zéro

```powershell
docker compose down                                   # arrêter, garder les données
docker compose --env-file ./server/.env up -d         # relancer (rapide, images en cache)
docker compose down -v                                # arrêter ET effacer la base + les uploads
```

---

## Optionnel : base source Oracle

Seulement pour tester le connecteur Oracle (l'image est lourde).

```powershell
docker compose --env-file ./server/.env --profile oracle up -d
docker compose logs -f oracle                         # attendre "DATABASE IS READY TO USE"
```

URL JDBC du connecteur Oracle depuis Docker : `jdbc:oracle:thin:@//oracle:1521/FREEPDB1`, driver `oracle.jdbc.OracleDriver`, utilisateur / mot de passe `askgo` / `askgo`. Depuis la machine : `//localhost:1521/FREEPDB1`.

Pour régénérer les données Oracle à partir des CSV (si les données AskGo ont changé) : `cd server/java-backend/DataTest/AskGo/oracle && python csv_to_oracle.py`.

---

## Questions fréquentes

| Situation | Que faire |
|---|---|
| « variable is not set » au lancement | Ajouter `--env-file ./server/.env` et vérifier que `server/.env` existe. |
| Port 3000 / 8080 / 5432 déjà pris | Arrêter l'autre application, ou changer le port dans `docker-compose.yml` (ou `DB_HOST_PORT`). |
| Le backend démarre encore | `docker compose logs -f backend` et attendre `Started AnomalyDetectionApplication`. |
| Le connecteur ne trouve pas la base | Dans Docker, l'hôte de la base est **`db`**, pas `localhost` (`jdbc:postgresql://db:5432/...`). |
| Nouveau `DB_PASSWORD` pas pris en compte | PostgreSQL ne l'applique qu'à la première création : `docker compose down -v` puis `up -d --build`. |
| Repartir complètement de zéro | `docker compose down -v` puis `docker compose --env-file ./server/.env up -d --build`. |
