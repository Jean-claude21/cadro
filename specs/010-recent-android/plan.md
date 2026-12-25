# Plan

- `ServiceCompat.startForeground` efface le type « traitement de média », et Android 15 refuse un service sans type : le demander directement au système.
- La CI essaie Android 8, 14, 15 et 16.
- Version 1.0.1, pour ne pas la confondre avec la 1.0.
