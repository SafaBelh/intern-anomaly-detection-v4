# Settings Feature

## Role

The settings feature contains the application settings screen. It presents configurable UI/application options and related account/admin panels that do not belong to a more specific feature.

## Beginner Mental Model

Settings is the control panel for cross-cutting preferences. If a setting belongs clearly to a connector, tenant, pipeline, or widget, keep it in that owning feature instead.

## Main Flow

```mermaid
flowchart TD
  User[User opens Settings] --> View[SettingsView.jsx]
  View --> Config[settingsViewConfig.js]
  View --> Parts[SettingsViewParts.jsx]
  Parts --> Utils[settingsViewUtils.js]
```

## Folder Map

```txt
settings/
  components/   Settings sections, config, and helper utilities
  pages/        Route-level settings screen
  utils/        Placeholder for settings-only helpers
```

## Important Files

| File | Responsibility |
|---|---|
| `pages/SettingsView.jsx` | Route-level screen. |
| `components/SettingsViewParts.jsx` | Reusable settings panels/sections. |
| `components/settingsViewConfig.js` | Declarative settings labels/options/groups. |
| `components/settingsViewUtils.js` | Display helpers. |
| `utils/README.md` | Notes where settings-only utilities belong. |

## Key Concepts

| Concept | Meaning |
|---|---|
| Cross-cutting setting | Preference that affects the app generally, not one domain object. |
| Feature-owned setting | Configuration that belongs in a domain feature, such as pipeline tolerance or widget radius. |
| Declarative config | Settings metadata kept in config objects instead of scattered JSX labels. |

## Pitfalls

- Do not put connector, tenant, pipeline, or widget configuration here if that feature owns the lifecycle.
- Do not create global settings that the backend does not persist or enforce.
- Keep `settingsViewConfig.js` as the central place for labels/options when possible.

## Verification

Run from the frontend project root, meaning the directory that contains the root frontend README:

```powershell
npm run build
npx eslint src
```

Manual check: open Settings and verify each section renders, labels remain clear, and no feature-specific workflow has been duplicated.
