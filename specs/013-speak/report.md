# Rapport

Essais automatiques sur Android 8, 14, 15 et 16, avec la caméra simulée. Aucun essai sur un vrai téléphone pour ce lot.

| N° | Résultat | Preuve |
|---|---|---|
| C1 | réussi en anglais, sur une voix de synthèse | `SpeakTest.whatIsSaidIsWrittenAndCorrected` ; le français et une vraie voix restent à juger sur un vrai téléphone |
| C2 | réussi | le même essai, `SpeechTest.captionsFollowTheTakeThroughTrimsAndCuts` |
| C3 | réussi | même dessin à l'écran et à l'export, `MontageTest` |
| C4 | réussi | `SpeechTest.captionsAndTextNeverShareAPlace` |
| C5 | réussi | `SpeechTest.aStoryToldAfterwardsWins` |
| C6 | réussi pour un son illisible | `SpeakTest.anUnreadableSoundIsSaidNotSuffered` |
| C7 | réussi | `SpeakTest.thePrompterShowsTheSentenceAndItsLength` ; c'est un dessin d'écran, jamais dans l'enregistrement |
| C8 | réussi | `SpeechTest.aSentenceHasALength`, capture de la section |
| C9 | réussi | `SpeechTest.cuttingEverythingIsRefused` et l'écran de coupe |
| C10 | réussi en logique | `SpeechTest.silencesAreFoundAroundWordsAndABreathIsKept`, `nobodySpeaksNothingIsProposed` |
| C11 | réussi | `SpeechTest.aCutMakesShotsThatFollowEachOther`, `MontageTest` |
| C12 | réussi | `ScreensTest`, captures relues |

## Trouvé et corrigé en testant

- Une quatrième ligne coupée en deux dépassait sous le prompteur : trois lignes entières maintenant.
