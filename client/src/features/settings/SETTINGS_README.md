# settings — les paramètres de l'application

## En bref

Cet écran regroupe les paramètres généraux de l'application. Les réglages propres à un connecteur, un tenant, un pipeline ou un widget restent dans leur propre module.

## Schéma

```mermaid
flowchart LR
  V["SettingsView.jsx"] --> C["settingsViewConfig.js<br/>libellés et options"]
  V --> P["SettingsViewParts.jsx<br/>les sections"]
  P --> U["settingsViewUtils.js"]
```

## Fichiers clés

| Fichier | Rôle |
|---|---|
| `pages/SettingsView.jsx` | La page |
| `components/SettingsViewParts.jsx` | Les sections de paramètres |
| `components/settingsViewConfig.js` | Les libellés, options et groupes, en un seul endroit |
| `components/settingsViewUtils.js` | Aides d'affichage |

## Comment ça marche

| Notion | En clair |
|---|---|
| Paramètre général | Touche toute l'application |
| Paramètre d'un module | Reste dans son module, par exemple la tolérance d'un pipeline |

## Exemple

```txt
Ajouter une option : la déclarer dans settingsViewConfig.js
→ elle apparaît dans la bonne section de SettingsView
```
