# Auth Feature

## Role

The auth feature owns login UI and normalized session state. It cooperates with `src/shared/api` for token storage, automatic refresh, and tenant headers.

## Beginner Mental Model

Auth answers three questions for the UI: who is connected, what role do they have, and which tenant context are they working in?

## Login Flow

```mermaid
sequenceDiagram
  participant User
  participant Login as LoginScreen.jsx
  participant API as authApi.js
  participant Backend as /auth/login
  participant Store as authSlice
  User->>Login: enter credentials
  Login->>API: loginRequest(credentials)
  API->>Backend: POST /auth/login
  Backend-->>API: token + user
  API-->>Login: session payload
  Login->>Store: sessionSynced
```

## Token Refresh Flow

```mermaid
flowchart TD
  Request[API request] --> ApiClient[apiClient]
  ApiClient --> Backend[Backend]
  Backend --> Unauthorized[401]
  Unauthorized --> Refresh[POST /auth/refresh]
  Refresh --> Retry[Retry original request]
  Refresh --> Clear[Clear session if refresh fails]
```

## Folder Map

```txt
auth/
  api/      Login request wrapper
  model/    Session slice, selectors, normalized useSession hook
  pages/    Login screen
  utils/    Auth-only utility placeholder
```

## Important Files

| File | Responsibility |
|---|---|
| `api/authApi.js` | Calls `POST /auth/login`. |
| `model/authSlice.js` | Initializes auth state from stored session and syncs token/user. |
| `model/authSelectors.js` | Central auth selectors. |
| `model/useSession.js` | Normalizes roles and active tenant/partner data for UI components. |
| `pages/LoginScreen.jsx` | Login form and submit behavior. |
| `pages/LoginScreen.module.css` | Login page styling. |
| `utils/README.md` | Notes where future auth-only utilities belong. |

## Key Concepts

| Concept | Meaning |
|---|---|
| `engine_admin` | Platform administrator. Can impersonate tenant scope through `adminTenantId`. |
| `tenant_admin` | Tenant administrator. Uses backend tenant scope directly. |
| `sso` | SSO viewer-like role in this UI; administrative controls are disabled. |
| `apiClient` | Shared Axios instance that attaches token, refreshes token, and sends `X-Tenant-ID` for engine admins. |

## Illustrative Example (Not Hardcoded)

The following values are examples only. They explain tenant impersonation; do not hardcode tenant ids or role assumptions.

```txt
User is engine admin.
User selects tenant "Clinique Nord".
Feature API passes adminTenantId=tenant-123.
apiClient turns that into X-Tenant-ID: tenant-123.
Backend returns tenant-scoped documents and alerts.
```

## Pitfalls

- Do not store tokens directly in feature components.
- Do not manually add `Authorization` headers outside `apiClient`.
- Do not infer role from the route. Use `useSession()` or selectors.
- SSO users are not full admins in this UI even if they can authenticate successfully.

## Verification

Run from the frontend project root, meaning the directory that contains the root frontend README:

```powershell
npm run build
npx eslint src
```

Manual check: log in as tenant admin and engine admin, then verify tenant-scoped requests still work after a token refresh.
