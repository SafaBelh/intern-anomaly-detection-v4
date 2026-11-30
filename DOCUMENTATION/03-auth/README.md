# 03 — Connexion (`auth/`)

## En bref

L'utilisateur envoie son nom d'utilisateur et son mot de passe ; il reçoit un jeton et son profil. Point important : **il n'y a pas de table `User`**. Un tenant *est* un compte : la ligne `ai_tenants` porte `username`, `password_hash`, `role`. L'administrateur est un tenant avec le rôle `ADMIN`.

## Schéma

```mermaid
flowchart TD
  IN["POST /api/auth/login<br/>username + mot de passe"] --> F{"le compte existe ?"}
  F -->|non| E1["401"]
  F -->|oui| P{"mot de passe correct ?<br/>(BCrypt)"}
  P -->|non| E2["401"]
  P -->|oui| A{"compte actif ?"}
  A -->|non| E3["403"]
  A -->|oui| T["JWT : sub, tenant_id, roles, exp<br/>+ profil (nom, couleur, initiales)"]
```

## Fichiers clés

| Fichier | Rôle |
|---|---|
| [`AuthService.java`](../../server/java-backend/src/main/java/com/anomaly/detection/auth/AuthService.java) | Vérifie le mot de passe, crée le jeton, construit le profil |
| [`web/AuthController.java`](../../server/java-backend/src/main/java/com/anomaly/detection/auth/web/AuthController.java) | `/auth/login` et `/auth/refresh` |
| [`dto/LoginResponseDTO.java`](../../server/java-backend/src/main/java/com/anomaly/detection/auth/dto/LoginResponseDTO.java) | Réponse : `access_token`, `token_type`, `expires_in`, `user` |
| [`enums/Role.java`](../../server/java-backend/src/main/java/com/anomaly/detection/auth/enums/Role.java) | `ADMIN`, `TENANT` |

## Comment ça marche

- `POST /api/auth/login` : vérifie le compte, le mot de passe (BCrypt), puis que le compte est actif.
- Le jeton contient le `tenant_id` : c'est lui qui limite toutes les requêtes suivantes à ce tenant (voir [01](../01-config/)).
- `expires_in` est en **secondes** (la configuration `JWT_EXPIRATION` est en millisecondes).
- `POST /api/auth/refresh` : avec un jeton valide, renvoie un nouveau jeton, sans redemander le mot de passe.
- Le profil renvoyé contient aussi un « logo » : les initiales du nom (« ACME Corporation » → `AC`).
- Les rôles sont comparés tels quels (`hasAuthority("ADMIN")`), sans préfixe `ROLE_`.
- Le premier compte `admin` est créé au démarrage à partir de `ADMIN_PASSWORD` ; les autres tenants sont créés par l'admin (voir [04](../04-tenant/)).
