# Rapport

Essais automatiques sur Android 8, 14, 15 et 16, avec la caméra simulée. Aucun essai sur un vrai téléphone pour ce lot : c'est dit critère par critère.

| N° | Résultat | Preuve |
|---|---|---|
| C1 | réussi | `GuideTest.asksOnceChecksThenLetsFilm` |
| C2 | réussi | `GuideTest`, `DirectorTest` |
| C3 | réussi en logique | `DirectorTest` ; la voix entendue reste à juger sur un vrai téléphone |
| C4 | réussi en logique | `CoachTest`, `DirectorTest` ; les seuils restent à confirmer sur un vrai téléphone |
| C5 | réussi | `CoachTest` |
| C6 | réussi | `DirectorTest` |
| C7 | réussi en logique | `DirectorTest` ; à confirmer avec un vrai micro |
| C8 | réussi | `GuideTest.aPlanChainsByItself`, `waitingHoldsTheChain` |
| C9 | réussi | `GuideTest` : le calque est un dessin d'écran, l'enregistrement vient directement de la caméra |
| C10 | réussi | `GuideTest.everyTakeIsKeptComparedAndChosen` |
| C11 | réussi en logique | `DirectorTest` ; la lecture du regard n'a pas été essayée sur un vrai visage |
| C12 | réussi | `GuideTest`, `ScreensTest` |
| C13 | réussi | manifeste sans Internet ; l'envoi de statistiques de ML Kit est retiré |
| C14 | réussi après correction | `ScreensTest`, captures relues |

## Trouvé et corrigé en testant

- L'écran qui se ferme éteignait la caméra et la voix que le suivant venait d'ouvrir. Chaque écran ne ferme plus que ce qu'il a ouvert.
- Sur petit téléphone avec grandes lettres, les boutons « Guide » et « Calque » cachaient le texte.
- Pendant l'enchaînement, le nom de la section se lisait mal sur une image claire.
- Quand le micro du téléphone tarde, Cadro abandonnait la prise et attendait pour toujours, décompte figé. Il attend maintenant 8 secondes, puis propose de recommencer.
