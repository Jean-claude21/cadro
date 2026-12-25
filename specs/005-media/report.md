# Rapport, 005 Images et vidéos

Preuve : essais automatiques sur émulateurs Android 8 et Android 14 (CI), et version signée pilotée à la voix sur un Android 14 distant, le 25 décembre 2026.

| | Résultat | Constaté |
|---|---|---|
| M1 | Réussi | Sélecteur d'Android ouvert sans permission, deux images et une vidéo prises d'un coup. L'ordre du choix est demandé au système ; les anciens téléphones l'ignorent, les sections se déplacent ensuite |
| M2 | Réussi | Écran d'ajout : un temps pour toutes les images ; réglage par section ensuite |
| M3 | Réussi | `whatIsImportedIsCopiedAndReadable`, original supprimé |
| M4 | Réussi | `picturesFillTheVerticalFrameAsTheyWereCropped`, au pixel |
| M5 | Réussi | `aPictureTakenSidewaysStandsUp`, et vidéos couchées : `playingGoesFromOneClipToTheNext`. Corrigé en route : Android 8 lisait et exportait couché |
| M6 | Réussi | `aPictureMovesGentlyOnlyWhenAsked`, mesuré dans l'image |
| M7 | Réussi | `trimmingStaysInsideTheFile` |
| M8 | Réussi | `trimmingStaysInsideTheFile`, `continueLosesNothingAndSilencesTheWord` |
| M9 | Réussi | `whatIsImportedIsCopiedAndReadable`, fichiers faux refusés |
| M10 | Réussi | `aNewTakeKeepsTheOldOne` |
