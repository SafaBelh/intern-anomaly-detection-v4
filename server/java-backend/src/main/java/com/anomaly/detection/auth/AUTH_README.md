# auth — connexion et création du JWT

## Ce que fait ce dossier

`auth` authentifie un utilisateur (admin ou tenant) et crée le **JWT** que portent toutes les autres requêtes. Un « utilisateur » est une ligne `Tenant` avec un `username`, un mot de passe haché et un `Role` (`ADMIN` ou `TENANT`). La vérification du jeton et la chaîne de filtres sont dans [security](../security/SECURITY_README.md) et `config` ; ici, il n'y a que la connexion et le rafraîchissement.

```mermaid
flowchart LR
  U["Utilisateur"] -->|"POST /auth/login"| AS["AuthService.login"]
  AS -->|"valide"| JWT["JwtService → JWT signé (claim roles)"]
  JWT --> U
  U -->|"Bearer JWT à chaque requête"| API["le reste de /api"]
```

## Endpoints — `AuthController` (`/auth`)

`/auth/login` est public ; `/auth/refresh` demande un utilisateur connecté.

| Méthode | Chemin | Corps | Renvoie | Rôle |
|---|---|---|---|---|
| POST | `/api/auth/login` | `LoginRequest { username, password }` | `LoginResponseDTO` (jeton + profil) | Se connecter et recevoir un JWT. |
| POST | `/api/auth/refresh` | — (connecté) | `TokenResponse { token, "Bearer", expiresIn }` | Recevoir un nouveau JWT. |

## Fonctions importantes

| Fonction | Rôle |
|---|---|
| `AuthService.login(username, password)` | Vérifie les identifiants et construit `LoginResponseDTO` (erreur si mauvais mot de passe ou compte désactivé). |
| `JwtService.generateToken(tenantId, username, {roles})` | Signe le JWT avec le claim `roles` utilisé par `SecurityConfig`. |

## Fichiers

```txt
auth/
  AuthService                contrôle des identifiants + réponse de connexion
  dto/                       LoginRequest, LoginResponseDTO, TokenResponse
  enums/Role                 ADMIN | TENANT
  web/AuthController         POST /login, POST /refresh
```

Documentation complète : [DOCUMENTATION/03-auth](../../../../../../../../../DOCUMENTATION/03-auth/).
