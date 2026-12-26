# Rapport

Serveur essayé sur PGlite et sur un vrai Postgres 17. Téléphone, serveur et assistant essayés ensemble sur un Android simulé. Aucun essai encore sur un vrai téléphone ni avec un vrai assistant ; le serveur est en ligne en staging (voir `online.md`).

| N° | Résultat | Preuve |
|---|---|---|
| C1 | réussi | `ConnectTest.withoutAnAccountNothingIsSaid`, `withoutNetworkEverythingElseStillWorks` |
| C2 | réussi | essais du serveur, puis critères L2 à L4 en ligne |
| C3 | réussi | `SheetTest`, essais du serveur |
| C4 | réussi avec un client écrit pour l'essai | `ConnectTest`, critère L6 en ligne ; pas encore avec un vrai assistant |
| C5 | réussi | `ConnectTest.anAssistantPreparesChangesAndThePersonTakesBack` |
| C6 | réussi | le même essai, et `SheetTest` |
| C7 | réussi | `ConnectTest.titleAndDescriptionAreReadCorrectedAndCopied` |
| C8 | réussi | `ConnectTest.itSpeaksOnlyWhenOpenedOrLeft`, critères L7 et L12 en ligne |
| C9 | réussi | `ConnectTest.aTemplateSentByALinkOpensWithoutAnAccount`, critère L8 en ligne |
| C10 | réussi | essais du serveur sur un vrai Postgres, critère L10 en ligne |
| C11 | réussi | essais du serveur, critère L9 en ligne |
| C12 | réussi | essais du serveur, `ConnectTest.itSpeaksOnlyWhenOpenedOrLeft`, critère L11 en ligne |
| C13 | réussi | pages relues en français ; application mise à jour |
| C14 | réussi | `ScreensTest`, captures ; pages du serveur vues sur ordinateur et téléphone, clair et sombre |

## Trouvé et corrigé en testant

- Dans un vrai navigateur, tous les formulaires étaient refusés : l'en-tête `referrer-policy: no-referrer` cachait d'où ils venaient. Les essais automatiques ne le voyaient pas ; l'un d'eux le surveille maintenant.
- Sur un petit téléphone, le bouton « Se connecter » passait à la ligne.
- Une vidéo d'un ancien téléphone restait dans le compte : elle se retire maintenant depuis la page Vidéos.
- Un nom trop long ne perdait pas de lettre : l'essai lisait trop tôt. Il attend maintenant la dernière.
- Les essais d'écran reprenaient sur n'importe quel fil d'exécution et arrêtaient parfois l'application. Avec l'outil recommandé, l'arrêt n'est pas revenu.
