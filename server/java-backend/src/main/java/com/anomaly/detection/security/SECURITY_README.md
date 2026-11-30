# security — JWT, chiffrement et jetons des widgets

## Ce que fait ce dossier

`security` contient les trois briques d'authentification : le **JWT de l'appli** que portent les utilisateurs, le **chiffrement** des identifiants stockés, et la **vérification des jetons widget** signés par un ERP. Les règles d'accès et la chaîne de filtres sont dans [config](../config/CONFIG_README.md). Pas d'endpoint.

| Fichier | Rôle |
|---|---|
| `JwtService.java` | Crée et vérifie le JWT des utilisateurs (`Authorization: Bearer`). |
| `AttributeEncryptor.java` | Converter JPA qui chiffre les colonnes sensibles (mots de passe ERP, jetons). |
| `WidgetTokenService.java` | Vérifie les jetons **signés par un ERP** avec la clé publique du connecteur. |

## JWT de l'appli — `JwtService`

Signe un jeton qui contient l'id du tenant et le claim `roles` (utilisé par `SecurityConfig`), et le vérifie à chaque requête. La connexion et le rafraîchissement sont dans [auth](../auth/AUTH_README.md).

## Chiffrement des identifiants — `AttributeEncryptor`

Un `@Converter` appliqué aux champs sensibles (par exemple le mot de passe JDBC d'un connecteur). Les valeurs sont stockées au format `ENC:` avec un sel propre à chaque valeur : aucun identifiant n'est enregistré en clair. Utilise la variable `ENCRYPTION_KEY`.

## Jetons des widgets — `WidgetTokenService`

```mermaid
sequenceDiagram
  participant ERP as Backend ERP (clé privée)
  participant W as Widget JS
  participant API as AnomalyIQ /widgets
  ERP-->>W: JWT RS256 de courte durée
  W->>API: Bearer <JWT>
  API->>API: verify() avec la clé publique du connecteur — émetteur, audience, expiration, scopes
  API-->>W: données du tenant
```

`verify(authorizationHeader)` renvoie un `WidgetAuth` (connectorId + externalId + scopes) après avoir vérifié la signature et la validité du jeton ; `requireScope(auth, scope)` vérifie le scope de chaque endpoint. **Aucun secret partagé** : la clé privée reste chez l'ERP. Voir [widget](../widget/WIDGET_README.md).

## Fonctions importantes

| Fonction | Rôle |
|---|---|
| `JwtService.generateToken(id, username, claims)` / `validateToken` | Créer / vérifier le JWT de l'appli. |
| `WidgetTokenService.verify(authorizationHeader)` | Signature + validité → `WidgetAuth`. |
| `WidgetTokenService.requireScope(auth, scope)` | Contrôle du scope par endpoint. |
| `AttributeEncryptor.convertToDatabaseColumn / convertToEntityAttribute` | Chiffrement / déchiffrement transparent. |

Documentation complète : [DOCUMENTATION/02-security](../../../../../../../../../DOCUMENTATION/02-security/).
