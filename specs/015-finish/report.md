# Rapport

Essais automatiques sur Android 8, 14, 15 et 16, avec la caméra simulée. Aucun essai sur un vrai téléphone pour ce lot.

| N° | Résultat | Preuve |
|---|---|---|
| C1 | réussi | `MontageTest.transitionsLeaveTheLengthAndShowOnlyAtTheEdges` |
| C2 | réussi | `MontageTest.aBrandShowsInTheFileAndInThePlayer`, `FinishTest.aBrandIsCreatedDressesItsVideosAndGoesWithoutThem` |
| C3 | réussi après correction | `FinishTest.aLyingVideoIsFilmedLying`, `MontageTest.aLyingVideoIsWrittenLying` |
| C4 | réussi sur un portrait en photo | `FinishTest.whatIsBehindSomebodyChangesAndComesBack`, captures relues ; la qualité du contour sur une personne qui bouge reste à voir sur un vrai téléphone |
| C5 | réussi | `FinishTest.withoutAnybodyNothingChanges` |
| C6 | réussi | `FinishTest.aBrandIsCreatedDressesItsVideosAndGoesWithoutThem` |
| C7 | réussi | `FinishTest.aLyingVideoLeavesWithItsNumberAndItsBrand` |
| C8 | réussi | `FinishTest.correctionsAreNotedTickedAndRemembered` |
| C9 | réussi | `FinishTest.theVideoIsComparedWithTheRequest` et les essais du domaine |
| C10 | réussi | `ProjectStoreTest` |
| C11 | réussi | `ScreensTest`, captures relues |

## Trouvé et corrigé en testant

- Téléphone couché : le sens était lu avant que l'écran ait fini de tourner, et le fichier sortait vertical. Il est relu une fois l'écran tourné.
- Une image changée gardait son ancien aperçu ; la marque ne suivait pas toutes ses vidéos.
- Les fichiers inutiles n'étaient plus effacés dès qu'une marque existait.

## À voir sur un vrai téléphone

Le détourage d'une personne qui bouge, et le temps qu'il prend.
