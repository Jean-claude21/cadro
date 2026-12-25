# Plan

- `features/home`, `features/templates`, `features/video`, `features/settings` ; `Navigation.kt` les relie.
- `packages/media` commence par `LoopingVideo` (ExoPlayer, relâché dès que l'écran n'est plus visible).
- Les changements partent dans `tools.scope` : ils se terminent même si l'écran se ferme.
