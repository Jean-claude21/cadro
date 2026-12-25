# Rapport, 006 Textes et lecture

Preuve : essais automatiques sur émulateurs Android 8 et Android 14 (CI), et version signée pilotée à la voix sur un Android 14 distant, le 25 décembre 2026.

| | Résultat | Constaté |
|---|---|---|
| T1 | Réussi | Onglet Textes photographié, texte écrit dans le parcours ; haut et bas mesurés dans l'image |
| T2 | Réussi | `oneStyleForAllRemovesExceptions`, écran des styles photographié |
| T3 | Réussi | `textsToReview` |
| T4 | Réussi | `textsAreBurnedOnlyWhenAsked` : rien hors de la bande prévue |
| T5 | Réussi | `playingGoesFromOneClipToTheNext`. Corrigé en route : la lecture pouvait attendre sans fin entre deux clips, elle repart seule |
| T6 | Réussi en partie | Pause et reprise jouées ; toucher la bande codé, non joué automatiquement |
