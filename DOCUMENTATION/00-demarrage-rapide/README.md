# 00 — Démarrage rapide : lancer AnomalyIQ et le voir fonctionner

## En bref

Le chemin le plus court entre « je viens de récupérer le projet » et « je vois des anomalies, des alertes et un budget à l'écran ». Il suffit de **Docker Desktop** : rien d'autre à installer (ni Java, ni Node, ni Python, ni PostgreSQL).

Deux démos sont proposées. Chaque étape a sa capture d'écran, avec un **cadre orange autour de ce qu'il faut cliquer**, et chaque démo a une vidéo :

| Démo | Ce qu'elle montre | Vidéo (~5 min) |
|---|---|---|
| **A · AskGo** | 3 organisations réelles (INAMI, Ordi, KCE) dans une même base ERP ; les tenants sont créés à partir d'un fichier JSON | [askgo/walkthrough.webm](askgo/walkthrough.webm) |
| **B · GroundTruth** | Un petit jeu de données entièrement connu ; on crée le tenant soi-même et on le relie | [groundtruth/walkthrough.webm](groundtruth/walkthrough.webm) |

> Les vidéos restent en local (fichiers lourds, non versionnés). Les captures d'écran sont dans [`askgo/`](askgo/) et [`groundtruth/`](groundtruth/).

## Aperçu en images

| Connexion | Assistant ERP | Déploiement |
|---|---|---|
| <img src="askgo/01-login.png" width="260"> | <img src="askgo/04-assistant-import.png" width="260"> | <img src="askgo/17-step-tenants-deployed.png" width="260"> |
| **Anomalies** | **Alertes** | **Budget** |
| <img src="askgo/30-anomaly-detail.png" width="260"> | <img src="askgo/31-alerts.png" width="260"> | <img src="askgo/33-budget-tenant.png" width="260"> |

## Le parcours

```mermaid
flowchart LR
  A["1 · Lancer<br/>Docker"] --> B["2 · Créer<br/>le connecteur"]
  B --> C["3 · Tenants<br/>importés ou reliés"]
  C --> D["4 · Déployer"]
  D --> E["5 · Voir<br/>séries · anomalies<br/>alertes · budget"]
```

---

## Partie 1 — Lancer l'application (une seule fois, ~10 min)

**1. Démarrer Docker Desktop** et attendre le message *Engine running*.

**2. Récupérer le code et ouvrir un terminal dedans** (PowerShell sous Windows) :

```powershell
git clone https://github.com/SafaBelh/Intern_2026_Anomaly_Detection_All_Services.git
cd Intern_2026_Anomaly_Detection_All_Services
```

**3. Créer le fichier de configuration** `server/.env` :

```powershell
copy server\.env.example server\.env
```

Ouvrir `server/.env` et mettre ces lignes (valeurs prévues pour un test en local) :

```env
DB_PASSWORD=@Heisbytheriver123
ADMIN_PASSWORD=admin123
JWT_SECRET=my-local-development-jwt-secret-key-that-is-secure-and-long-enough-32-bytes-env
ENCRYPTION_KEY=my-local-dev-encryption-key-24chars!!
```

> À noter : ce `DB_PASSWORD` est déjà écrit dans les fichiers de connecteur de démo, donc rien à retaper. Avec un autre mot de passe, il faut le saisir à l'étape *Connexion*.

**4. Construire et démarrer :**

```powershell
docker compose --env-file ./server/.env up -d --build
```

Le premier lancement prend 5 à 15 minutes. Il crée aussi automatiquement les deux bases sources de démo : `askgo` (démo A) et `gt_source` (démo B).

**5. Vérifier :** `docker compose --env-file ./server/.env ps` → attendre que `backend` affiche **(healthy)**, puis ouvrir **http://localhost:3000** et se connecter avec **`admin`** / **`admin123`**.

Plus de détails sur Docker : [DOCKER.md](../../DOCKER.md).

---

## Partie 2 — Démo A · AskGo (3 tenants à partir d'un fichier JSON)

| # | Action | Capture |
|---|---|---|
| 1 | Se connecter avec **`admin`** / **`admin123`**. | [01](askgo/01-login.png) |
| 2 | Menu de gauche → **Intégrations**. | [02](askgo/02-menu-integrations.png) |
| 3 | Cliquer sur la bulle rouge **Assistant ERP** (en bas à droite). | [03](askgo/03-assistant-bubble.png) |
| 4 | **« J'ai déjà le JSON — importer »** → choisir `server/java-backend/DataTest/AskGo/askgo_connector.json`. L'assistant le vérifie et ouvre le formulaire *Nouveau connecteur ERP* déjà rempli. | [04](askgo/04-assistant-import.png) · [05](askgo/05-assistant-validated.png) |
| 5 | **Identité** (déjà remplie) → **Suivant**. | [06](askgo/06-step-identite.png) |
| 6 | **Connexion** : dans *URL JDBC*, remplacer `localhost` par **`db`** → `jdbc:postgresql://db:5432/askgo` → **Tester la connexion** → *Connection successful* → **Suivant**. | [07](askgo/07-step-connexion-url.png) · [08](askgo/08-step-connexion-ok.png) |
| 7 | **Pipelines** → onglet **Factures** → **Exécuter** sous la requête SQL : les lignes source s'affichent. Puis onglet **Commandes** → **Exécuter** → **Suivant**. | [09](askgo/09-step-pipelines.png) · [10](askgo/10-step-pipelines-factures-data.png) · [11](askgo/11-step-pipelines-commandes-data.png) |
| 8 | **Budget** → **Exécuter** sous le SQL du budget : les lignes de budget s'affichent → **Suivant**. | [12](askgo/12-step-budget.png) · [13](askgo/13-step-budget-data.png) |
| 9 | **Tenants** → **Importer fichier** → choisir `server/java-backend/DataTest/AskGo/askgo_tenants.json`. INAMI, Ordi et KCE sont créés, reliés et **ACTIF**. | [14](askgo/14-step-tenants-import.png) |
| 10 | **Sauvegarder le connecteur**. | [15](askgo/15-step-tenants-save.png) |
| 11 | **Déployer vers 3 tenant(s)** → attendre *Déploiement terminé — 3/3* (~30 s). | [16](askgo/16-step-tenants-deploy.png) · [17](askgo/17-step-tenants-deployed.png) |
| 12 | **Suivant** → **Aperçu** → **Suivant**. | [18](askgo/18-step-apercu.png) |
| 13 | **Résumé** → **Créer le connecteur** (enregistre et ferme le formulaire). | [19](askgo/19-step-resume.png) |

Ensuite, passer à la **Partie 4** avec le tenant **INAMI**.

---

## Partie 3 — Démo B · GroundTruth (créer le tenant soi-même)

GroundTruth n'a pas de fichier de tenants : on crée d'abord un tenant de la plateforme, puis on y relie le tenant ERP du connecteur (`groundtruth`). Ça marche sur une appli neuve comme après la démo A. Pour repartir d'une appli vide : `docker compose --env-file ./server/.env down -v` puis `up -d`.

| # | Action | Capture |
|---|---|---|
| 1 | Se connecter avec **`admin`** / **`admin123`**. | [01](groundtruth/01-login.png) |
| 2 | Menu de gauche → **Tenants** → **＋ Nouveau tenant**. | [02](groundtruth/02-menu-tenants.png) · [03](groundtruth/03-tenants-new.png) |
| 3 | Nom : **`test`** → **Suivant**. | [04](groundtruth/04-tenant-step1.png) |
| 4 | Cliquer sur **« Utiliser : test »** (nom d'utilisateur), mot de passe **`Test@2026!`** → **Créer le tenant**. Symboles acceptés dans le mot de passe : `@ $ ! % * ? &`. | [05](groundtruth/05-tenant-step2.png) |
| 5 | Les identifiants s'affichent une seule fois → **J'ai sauvegardé les credentials**. | [06](groundtruth/06-tenant-created.png) |
| 6 | Menu de gauche → **Intégrations** → bulle **Assistant ERP** → **« J'ai déjà le JSON — importer »** → choisir `server/java-backend/DataTest/GroundTruth/gt_connector_adapter.json`. | [07](groundtruth/07-menu-integrations.png) · [08](groundtruth/08-assistant-bubble.png) · [09](groundtruth/09-assistant-import.png) · [10](groundtruth/10-assistant-validated.png) |
| 7 | **Identité** → **Suivant**. | [11](groundtruth/11-step-identite.png) |
| 8 | **Connexion** : URL → `jdbc:postgresql://db:5432/gt_source` → **Tester la connexion** → **Suivant**. | [12](groundtruth/12-step-connexion-url.png) · [13](groundtruth/13-step-connexion-ok.png) |
| 9 | **Pipelines** → **Factures** → **Exécuter** ; **Commandes** → **Exécuter** → **Suivant**. | [14](groundtruth/14-step-pipelines.png) · [15](groundtruth/15-step-pipelines-factures-data.png) · [16](groundtruth/16-step-pipelines-commandes-data.png) |
| 10 | **Budget** → **Exécuter** → **Suivant**. | [17](groundtruth/17-step-budget.png) · [18](groundtruth/18-step-budget-data.png) |
| 11 | **Tenants** : ouvrir la ligne **GroundTruth Co** (flèche à droite) → **Lier au tenant plateforme…** → choisir **test** → cliquer sur l'interrupteur pour qu'il passe **ACTIF**. | [19](groundtruth/19-step-tenants.png) · [20](groundtruth/20-step-tenants-link.png) · [21](groundtruth/21-step-tenants-activate.png) |
| 12 | **Sauvegarder le connecteur** → **Déployer vers 1 tenant(s)** → *Déploiement terminé* (quelques secondes). | [22](groundtruth/22-step-tenants-save.png) · [23](groundtruth/23-step-tenants-deploy.png) · [24](groundtruth/24-step-tenants-deployed.png) |
| 13 | **Suivant** → **Aperçu** → **Suivant** → **Résumé** → **Créer le connecteur**. | [25](groundtruth/25-step-apercu.png) · [26](groundtruth/26-step-resume.png) |

Ensuite, passer à la **Partie 4** avec le tenant **test**.

---

## Partie 4 — Voir les résultats (les deux démos)

Penser à faire défiler chaque page : la plupart ont d'autres graphiques et tableaux plus bas.

| Où | Ce qu'on voit | AskGo | GroundTruth |
|---|---|---|---|
| Intégrations → carte du connecteur → **Rapport** | *Rapport d'exécution* : tenants **SUCCESS**, documents importés, anomalies par tenant | [20](askgo/20-connector-card.png) · [21](askgo/21-report.png) | [27](groundtruth/27-connector-card.png) · [28](groundtruth/28-report.png) |
| **Tenants** | AskGo : INAMI, Ordi, KCE · GroundTruth : test | [22](askgo/22-tenants.png) | [29](groundtruth/29-tenants.png) |
| **Pipelines** | Un pipeline *facture* + un pipeline *commande* par tenant (AskGo : 6) | [23](askgo/23-pipelines.png) | [30](groundtruth/30-pipelines.png) |
| Pipelines → bouton **✦ Analyse ML** sur une carte | L'analyse complète du pipeline : volumes, taux d'anomalie, tendances, graphiques par série, scores | [24](askgo/24-pipeline-ml-button.png) · [25](askgo/25-pipeline-ml.png) | [31](groundtruth/31-pipeline-ml-button.png) · [32](groundtruth/32-pipeline-ml.png) |
| **Séries** → un pipeline → une série | La « normale » apprise de chaque série : moyenne, écart-type, bande de tolérance, historique, saisonnalité | [26](askgo/26-series.png) · [27](askgo/27-series-list.png) · [28](askgo/28-series-detail.png) | [33](groundtruth/33-series.png) · [34](groundtruth/34-series-list.png) · [35](groundtruth/35-series-detail.png) |
| **Anomalies** → en ouvrir une | Le montant comparé à la zone habituelle de sa série | [29](askgo/29-anomalies.png) · [30](askgo/30-anomaly-detail.png) | [36](groundtruth/36-anomalies.png) · [37](groundtruth/37-anomaly-detail.png) |
| **Alertes** | Les anomalies à traiter, avec une jauge *montant / seuil / normale* | [31](askgo/31-alerts.png) | [38](groundtruth/38-alerts.png) |
| **Budget** → choisir le tenant dans le sélecteur (en haut à droite) | Alloué / liquidé / engagé / projeté, consommation mensuelle, lignes en dépassement ; onglet **Synthèse globale** pour l'équation du budget | [32](askgo/32-budget-global.png) · [33](askgo/33-budget-tenant.png) · [34](askgo/34-budget-synthese.png) | [39](groundtruth/39-budget-global.png) · [40](groundtruth/40-budget-tenant.png) · [41](groundtruth/41-budget-synthese.png) |
| **Dashboard** | Le centre de contrôle admin : tenants, factures, anomalies, pipelines, alertes, tendances sur 12 mois | [35](askgo/35-dashboard.png) | [42](groundtruth/42-dashboard.png) |

C'est toute la boucle du produit : **connecteur ERP → tenants → pipelines → séries → anomalies → alertes → budget**. Pour comprendre comment ça marche : [documentation](../README.md).

## Aller plus loin avec GroundTruth

Les anomalies 2026 prévues dans GroundTruth (connues à l'avance, voir [GROUND_TRUTH.md](../../server/java-backend/DataTest/GroundTruth/GROUND_TRUTH.md)) se chargent *après* le premier déploiement :

```powershell
Get-Content server/java-backend/DataTest/GroundTruth/gt_2026_anomalies.sql | docker compose --env-file ./server/.env exec -T db psql -U postgres -d gt_source
```

Puis relancer les pipelines. Pour tester le score d'une facture à la main : [17-tests](../17-tests/).
