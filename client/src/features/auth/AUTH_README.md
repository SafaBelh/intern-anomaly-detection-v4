# auth — la connexion et la session

## En bref

Ce module gère l'écran de connexion et la session. Il répond à trois questions : qui est connecté, avec quel rôle, et sur quel tenant.

## Schéma

```mermaid
sequenceDiagram
  participant U as Utilisateur
  participant L as LoginScreen.jsx
  participant B as POST /auth/login
  participant S as authSlice
  U->>L: identifiant + mot de passe
  L->>B: connexion
  B-->>L: jeton + utilisateur
  L->>S: session enregistrée
```

Après un `401`, `apiClient` appelle `POST /auth/refresh` puis relance la requête. Si le rafraîchissement échoue, la session est vidée.

## Fichiers clés

| Fichier | Rôle |
|---|---|
| `api/authApi.js` | Appel `POST /auth/login` |
| `model/authSlice.js` | La session (jeton, utilisateur) |
| `model/authSelectors.js` | Lecture de la session |
| `model/useSession.js` | Rôles et tenant actif, prêts pour les composants |
| `pages/LoginScreen.jsx` | Le formulaire de connexion |

## Comment ça marche

| Rôle | En clair |
|---|---|
| `engine_admin` | Admin de la plateforme. Peut consulter un tenant via `adminTenantId` |
| `tenant_admin` | Admin d'un tenant |
| `sso` | Lecture seule dans l'interface |

- Le jeton et l'en-tête `Authorization` sont gérés uniquement par `apiClient`.
- Le rôle se lit avec `useSession()`.

## Exemple

```txt
L'admin choisit le tenant « Clinique Nord »
→ adminTenantId = tenant-123
→ apiClient envoie X-Tenant-ID: tenant-123
→ le backend renvoie les données de ce tenant
```

Documentation complète : [DOCUMENTATION/03-auth](../../../../DOCUMENTATION/03-auth/).
