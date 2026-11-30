# 02 — Sécurité (`security/`)

## En bref

Trois briques de sécurité, utilisées par les autres dossiers :

| Classe | Question à laquelle elle répond |
|---|---|
| `JwtService` | Ce jeton vient-il bien de **notre** connexion ? |
| `WidgetTokenService` | Cette requête vient-elle bien d'un **ERP autorisé** ? |
| `AttributeEncryptor` | Comment stocker les mots de passe ERP pour qu'ils soient illisibles en base ? |

## Schéma

```mermaid
flowchart TD
  subgraph A["Utilisateurs de l'appli"]
    U["Connexion"] --> JWT["JwtService<br/>HMAC — nous gardons le secret<br/>durée 1 heure"]
  end
  subgraph B["ERP externe (widgets)"]
    ERP["Backend ERP<br/>signe avec SA clé privée"] --> WTS["WidgetTokenService<br/>RS256 — nous avons la clé publique<br/>durée max 10 minutes"]
  end
  subgraph C["Données stockées"]
    PWD["Mots de passe JDBC,<br/>jetons d'API"] --> AE["AttributeEncryptor<br/>AES-GCM → valeur ENC:…"]
  end
```

## Fichiers clés

| Fichier | Rôle |
|---|---|
| [`JwtService.java`](../../server/java-backend/src/main/java/com/anomaly/detection/security/JwtService.java) | Crée et vérifie les jetons de session |
| [`WidgetTokenService.java`](../../server/java-backend/src/main/java/com/anomaly/detection/security/WidgetTokenService.java) | Vérifie les jetons signés par un ERP (détail en [14](../14-widget/)) |
| [`AttributeEncryptor.java`](../../server/java-backend/src/main/java/com/anomaly/detection/security/AttributeEncryptor.java) | Chiffre / déchiffre automatiquement certains champs en base |

## Comment ça marche

**Jetons de session (`JwtService`)**
- Signés en HMAC (HS256) avec `JWT_SECRET` (32 octets minimum).
- `JWT_SECRET_CONFIGURED=true` est aussi demandé, pour confirmer que le secret n'est pas une valeur d'exemple.
- Contenu : `sub` (nom d'utilisateur), `tenant_id`, `roles`, `iat`, `exp`. Durée par défaut : 1 heure (`JWT_EXPIRATION`).
- Si la configuration est mauvaise, l'appli refuse de démarrer.

**Jetons des widgets (`WidgetTokenService`)**
- Signés par l'ERP avec sa clé privée (RS256). Nous ne gardons que la clé publique, sur le connecteur.
- Vérifications : signature, audience `anomalyiq-widgets`, expiration présente et **au plus 10 minutes** (`app.security.widget.token-max-lifetime-minutes`), `externalId` présent, scope demandé.
- Pourquoi deux systèmes : nos jetons, c'est nous qui les créons ; ceux des widgets, c'est l'ERP. Avec une paire de clés, aucun secret n'est partagé.

**Chiffrement (`AttributeEncryptor`)**
- AES-GCM, clé dérivée de `ENCRYPTION_KEY` (24 caractères minimum, 3 types de caractères).
- Sel et IV aléatoires pour chaque valeur : la même valeur donne un texte chiffré différent à chaque fois.
- Champs chiffrés : URL JDBC, mot de passe JDBC, jeton d'API (connecteur et lien tenant). Le nom d'utilisateur reste lisible.
- À noter : on ne peut pas faire de recherche SQL sur une colonne chiffrée.

```mermaid
flowchart LR
  P["texte en clair"] --> ENC["AES-GCM<br/>+ sel + IV aléatoires"]
  ENC --> OUT["ENC:base64 → colonne en base"]
  OUT -->|"lecture par Hibernate"| P2["texte en clair dans le code"]
```
