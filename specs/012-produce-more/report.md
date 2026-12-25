# Rapport

Essais automatiques sur Android 8, 14, 15 et 16, avec la caméra simulée. Aucun essai sur un vrai téléphone pour ce lot.

| N° | Résultat | Preuve |
|---|---|---|
| C1 | réussi | `ProduceTest.startsStayFirstAndEndsLast`, `everyVersionComesOut` |
| C2 | réussi | `ProduceTest.everyStartMeetsEveryEnd` |
| C3 | réussi | `everyVersionComesOut`, capture de la lecture |
| C4 | réussi pour les quatre versions et leurs noms | `everyVersionComesOut` ; l'arrêt au milieu n'a pas d'essai automatique |
| C5 | réussi | `ProduceTest.withoutStartsAndEndsNothingChanges` et les essais de la V1 |
| C6 | réussi | `aSessionFillsTwoVideosByPlace` |
| C7 | réussi | `ProduceTest.aSessionGroupsWhatSharesAPlace` |
| C8 | réussi en logique | la séance part toujours de ce qui manque ; quitter au milieu n'a pas d'essai automatique |
| C9 | réussi | `aShotServesInAnotherVideoAndSurvivesItsOwn` |
| C10 | réussi | le même essai efface la vidéo d'origine |
| C11 | réussi en logique | `ProduceTest.manyFilesFillThenAdd` ; le sélecteur du système ne se pilote pas en essai |
| C12 | réussi | `ScreensTest`, captures relues |

## Trouvé et corrigé en testant

- Quand le micro du téléphone tarde, une prise pouvait rester figée sur le décompte (corrigé aussi dans le lot 1).
