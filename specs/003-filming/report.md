# Rapport, 003 Filmer

Preuve : essais automatiques sur émulateurs Android 8 et Android 14 (CI), et version signée pilotée à la voix sur un Android 14 distant, le 25 décembre 2026.

| | Résultat | Constaté |
|---|---|---|
| C1 | Réussi | Version signée, permissions retirées : raison d'abord, puis demande d'Android ; caméra refusée, on dit où aller ; micro absent, prise gardée au doigt |
| C2 | Réussi | `fromNothingToASharedVideo`, `oneSentenceCreatesTheSectionFilmsAndFilesIt` |
| C3 | Réussi | Durée gardée exactement de 3 000 ms, export de 8 s à moins de 0,3 s sur émulateur |
| C4 | Réussi | Début de la prise mesuré après le décompte dans le fichier |
| C5 | Réussi | `continueKeepsWhatHappenedSinceThePlannedTime`, `continueLosesNothingAndSilencesTheWord` ; « Ça dépasse, +39 » à la voix |
| C6 | Réussi | `theOldTakeStaysWhenFilmingAgain`, `nextGoesThroughThePlanThenEnds` |
| C7 | Réussi | `aCallDropsOnlyTheUnfinishedTake`, `aCutTakeIsSaidAndTheRestIsKept` avec l'application tuée |
| C8 | Réussi en simulation | `lackOfSpaceIsSaidBeforeFilming` ; téléphone réellement plein non essayé |
| C9 | Réussi | Image verticale et son relus dans le fichier. Le format 1080 × 1920 dépend du téléphone |
| C10 | Réussi en partie | Choisir et ajouter une section : parcours. Retourner la caméra : codé, non prouvé, les émulateurs n'ont pas deux vraies caméras |
