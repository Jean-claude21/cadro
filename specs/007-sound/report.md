# Rapport, 007 Son

Preuve : essais automatiques sur émulateurs Android 8 et Android 14 (CI), et version signée pilotée à la voix sur un Android 14 distant, le 25 décembre 2026.

| | Résultat | Constaté |
|---|---|---|
| S1 | Réussi | `soundsAreHeardWhereTheyShouldBe`, silence mesuré |
| S2 | Réussi | Parcours : voix enregistrée pendant la lecture, arrêt seul à la fin |
| S3 | Réussi | Rien en base avant « Garder », vérifié dans le parcours |
| S4 | Réussi | Volume mesuré dans le fichier : plus bas seulement pendant la parole |
| S5 | Réussi | `musicTakesTheChosenPartAndFadesOut` ; avertissement présent à l'écran |
| S6 | Réussi | `usualMusicFilesAreHeard` (MP3, M4A, OGG), WAV dans les autres essais, faux fichier refusé |
| S7 | Réussi | `mutedSectionsAndSilencedMomentsAreQuiet`, silence mesuré |
