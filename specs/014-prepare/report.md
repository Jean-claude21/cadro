# Rapport

Essais automatiques sur Android 8, 14, 15 et 16, avec la caméra simulée. Aucun essai sur un vrai téléphone pour ce lot.

| N° | Résultat | Preuve |
|---|---|---|
| C1 | réussi | `PlanTest`, `PrepareTest.aRequestBecomesAVideoAndStaysReadable` |
| C2 | réussi | `PlanTest.nothingIsLostNorInvented` |
| C3 | réussi | `PlanTest.aRequestGivesItsRulesAndItsSections`, `PrepareTest` |
| C4 | réussi | `PlanTest.theFormAskedToAnAssistantIsUnderstood`, `PrepareTest.aTextSharedByAnotherAppIsRead` ; pas essayé avec un vrai assistant |
| C5 | réussi à l'écrit | `PrepareTest.anIdeaIsKeptCorrectedAndFilmed` ; la dictée reste à essayer sur un vrai téléphone |
| C6 | réussi | `PrepareTest.aTemplateTravelsAndAStrangeFileChangesNothing`, `PlanTest.aTemplateTravels` |
| C7 | réussi | les mêmes, `PlanTest.aStrangeFileIsRefused` |
| C8 | réussi | `ProjectStoreTest.whatWasThereBeforeIdeasIsStillThere` |
| C9 | réussi après correction | `ScreensTest`, captures relues |

## Trouvé et corrigé en testant

- L'introduction d'un texte collé disparaissait : elle devient le conseil de la première section.
- Sur petit téléphone avec grandes lettres, le clavier cachait les boutons du carnet d'idées.
